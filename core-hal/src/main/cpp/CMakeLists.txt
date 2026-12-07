cmake_minimum_required(VERSION 3.22.1)
project("form_serial" LANGUAGES C)

add_library(form_serial SHARED form_serial.c)

# Enforce 16 KB ELF page-size alignment for Android 15+ (API 35+)
target_link_options(form_serial PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(form_serial log)
