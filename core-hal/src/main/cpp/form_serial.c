#include <jni.h>
#include <fcntl.h>
#include <termios.h>
#include <unistd.h>
#include <errno.h>
#include <poll.h>
#include <stdint.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/eventfd.h>
#include <android/log.h>

#define LOG_TAG "FormSerialJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static speed_t to_baud(jint baud) {
    switch (baud) {
        case 4800:   return B4800;
        case 9600:   return B9600;
        case 19200:  return B19200;
        case 38400:  return B38400;
        case 57600:  return B57600;
        case 115200: return B115200;
        default:     return B19200;
    }
}

/**
 * Opens a TTY serial port with O_NONBLOCK + TIOCEXCL exclusive lock + an eventfd wakeup pipe.
 * Returns jintArray { serialFd, wakeupFd } on success, or null on failure.
 */
JNIEXPORT jintArray JNICALL
Java_app_form_hal_SerialPortNative_openPort(JNIEnv *env, jclass clazz, jstring jPath, jint baudRate) {
    const char *path = (*env)->GetStringUTFChars(env, jPath, NULL);
    if (!path) return NULL;

    int fd = open(path, O_RDWR | O_NOCTTY | O_NONBLOCK);
    if (fd < 0) {
        LOGE("open(%s) failed: %s", path, strerror(errno));
        (*env)->ReleaseStringUTFChars(env, jPath, path);
        return NULL;
    }

    // Exclusive lock to detect/prevent silent byte-stealing contention (e.g. LEKA)
    if (ioctl(fd, TIOCEXCL) < 0) {
        LOGE("ioctl(TIOCEXCL) on %s failed: %s", path, strerror(errno));
    }

    struct termios tty;
    memset(&tty, 0, sizeof(tty));
    if (tcgetattr(fd, &tty) != 0) {
        LOGE("tcgetattr(%s) failed: %s", path, strerror(errno));
        close(fd);
        (*env)->ReleaseStringUTFChars(env, jPath, path);
        return NULL;
    }

    speed_t speed = to_baud(baudRate);
    cfsetispeed(&tty, speed);
    cfsetospeed(&tty, speed);

    // Raw 8N1, no flow control
    cfmakeraw(&tty);
    tty.c_cflag |= (CLOCAL | CREAD);
    tty.c_cflag &= ~PARENB;
    tty.c_cflag &= ~CSTOPB;
    tty.c_cflag &= ~CSIZE;
    tty.c_cflag |= CS8;
    tty.c_cflag &= ~CRTSCTS;

    tcflush(fd, TCIOFLUSH);
    if (tcsetattr(fd, TCSANOW, &tty) != 0) {
        LOGE("tcsetattr(%s) failed: %s", path, strerror(errno));
        close(fd);
        (*env)->ReleaseStringUTFChars(env, jPath, path);
        return NULL;
    }

    int wakeFd = eventfd(0, EFD_NONBLOCK | EFD_CLOEXEC);
    if (wakeFd < 0) {
        LOGE("eventfd() failed: %s", strerror(errno));
        close(fd);
        (*env)->ReleaseStringUTFChars(env, jPath, path);
        return NULL;
    }

    (*env)->ReleaseStringUTFChars(env, jPath, path);

    jint fds[2] = { fd, wakeFd };
    jintArray result = (*env)->NewIntArray(env, 2);
    if (result) {
        (*env)->SetIntArrayRegion(env, result, 0, 2, fds);
    } else {
        close(fd);
        close(wakeFd);
    }
    return result;
}

/**
 * Kernel-level sleep via poll() waiting on serialFd or wakeupFd (zero busy-wait).
 * Return values:
 *   > 0 : bytes read into outBuf
 *     0 : timeout elapsed
 *    -2 : woken up by signalClose() (deterministic PAUSED_HANDOFF exit)
 *    -1 : I/O error
 */
JNIEXPORT jint JNICALL
Java_app_form_hal_SerialPortNative_readWithTimeout(
    JNIEnv *env, jclass clazz,
    jint serialFd, jint wakeupFd,
    jbyteArray outBuf, jint maxLen, jint timeoutMs
) {
    struct pollfd pfds[2];
    pfds[0].fd = serialFd;
    pfds[0].events = POLLIN;
    pfds[0].revents = 0;

    pfds[1].fd = wakeupFd;
    pfds[1].events = POLLIN;
    pfds[1].revents = 0;

    int rc = poll(pfds, 2, timeoutMs);
    if (rc == 0) return 0; // timeout
    if (rc < 0) {
        if (errno == EINTR) return 0;
        return -1;
    }

    if (pfds[1].revents & POLLIN) {
        uint64_t val = 0;
        (void)read(wakeupFd, &val, sizeof(val));
        return -2; // explicit close wakeup
    }

    if (pfds[0].revents & (POLLERR | POLLHUP | POLLNVAL)) {
        return -1;
    }

    if (pfds[0].revents & POLLIN) {
        if (maxLen <= 0 || !outBuf) return 0;
        jsize cap = (*env)->GetArrayLength(env, outBuf);
        if (maxLen > cap) maxLen = cap;
        if (maxLen <= 256) {
            uint8_t tmp[256];
            ssize_t n = read(serialFd, tmp, (size_t)maxLen);
            if (n < 0) {
                if (errno == EAGAIN || errno == EWOULDBLOCK) return 0;
                return -1;
            }
            if (n > 0) {
                (*env)->SetByteArrayRegion(env, outBuf, 0, (jsize)n, (const jbyte *)tmp);
            }
            return (jint)n;
        }
        jbyte *buf = (*env)->GetByteArrayElements(env, outBuf, NULL);
        if (!buf) return -1;
        ssize_t n = read(serialFd, buf, (size_t)maxLen);
        (*env)->ReleaseByteArrayElements(env, outBuf, buf, 0);
        if (n < 0) {
            if (errno == EAGAIN || errno == EWOULDBLOCK) return 0;
            return -1;
        }
        return (jint)n;
    }
    return 0;
}

static ssize_t write_all_fd(int serialFd, const uint8_t *ptr, jint length) {
    ssize_t total = 0;
    while (total < length) {
        ssize_t n = write(serialFd, ptr + total, (size_t)(length - total));
        if (n < 0) {
            if (errno == EAGAIN || errno == EWOULDBLOCK) {
                struct pollfd pfd = { .fd = serialFd, .events = POLLOUT, .revents = 0 };
                if (poll(&pfd, 1, 500) <= 0) break;
                continue;
            }
            return -1;
        }
        total += n;
    }
    return total;
}

JNIEXPORT jint JNICALL
Java_app_form_hal_SerialPortNative_writeBytes(
    JNIEnv *env, jclass clazz, jint serialFd, jbyteArray data, jint offset, jint length
) {
    if (length == 0) return 0;
    if (!data || offset < 0 || length < 0) return -1;
    jsize arrLen = (*env)->GetArrayLength(env, data);
    if (offset > arrLen - length) return -1;
    if (length <= 256) {
        uint8_t tmp[256];
        (*env)->GetByteArrayRegion(env, data, offset, length, (jbyte *)tmp);
        return (jint)write_all_fd(serialFd, tmp, length);
    }
    jbyte *buf = (*env)->GetByteArrayElements(env, data, NULL);
    if (!buf) return -1;
    ssize_t total = write_all_fd(serialFd, (const uint8_t *)(buf + offset), length);
    (*env)->ReleaseByteArrayElements(env, data, buf, JNI_ABORT);
    return (jint)total;
}

JNIEXPORT void JNICALL
Java_app_form_hal_SerialPortNative_signalClose(JNIEnv *env, jclass clazz, jint wakeupFd) {
    if (wakeupFd >= 0) {
        uint64_t one = 1;
        (void)write(wakeupFd, &one, sizeof(one));
    }
}

JNIEXPORT void JNICALL
Java_app_form_hal_SerialPortNative_closeFds(JNIEnv *env, jclass clazz, jint serialFd, jint wakeupFd) {
    if (serialFd >= 0) {
        ioctl(serialFd, TIOCNXCL);
        close(serialFd);
    }
    if (wakeupFd >= 0) {
        close(wakeupFd);
    }
}
