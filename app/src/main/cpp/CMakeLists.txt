cmake_minimum_required(VERSION 3.22.1)
project("txpty")

add_library(
        txpty
        SHARED
        txpty.cpp)

find_library(
        log-lib
        log)

find_library(
        android-lib
        android)

target_link_libraries(
        txpty
        ${log-lib}
        ${android-lib})

# Compile tx-pkg as a native PIE executable, packaged as libtxpkg.so
add_executable(
        txpkg
        tx-pkg/sqlite3.c
        tx-pkg/dynamic_paths.c
        tx-pkg/main.c
        tx-pkg/error.c
        tx-pkg/version.c
        tx-pkg/package.c
        tx-pkg/solver.c
        tx-pkg/database.c
        tx-pkg/repository.c
        tx-pkg/cache.c
        tx-pkg/transaction.c
        tx-pkg/extract.c
        tx-pkg/verify.c
        tx-pkg/rollback.c
        tx-pkg/recovery.c
        tx-pkg/lock.c
        tx-pkg/selfupdate.c
        tx-pkg/commands/cmd_update.c
        tx-pkg/commands/cmd_search.c
        tx-pkg/commands/cmd_info.c
        tx-pkg/commands/cmd_list.c
        tx-pkg/commands/cmd_install.c
        tx-pkg/commands/cmd_remove.c
        tx-pkg/commands/cmd_reinstall.c
        tx-pkg/commands/cmd_upgrade.c
        tx-pkg/commands/cmd_autoremove.c
        tx-pkg/commands/cmd_clean.c
        tx-pkg/commands/cmd_verify.c
        tx-pkg/commands/cmd_doctor.c
        tx-pkg/commands/cmd_repo.c
        tx-pkg/commands/cmd_channel.c
        tx-pkg/vendor/cjson.c
)

# Rename executable so AGP recognizes and packages it under lib/
set_target_properties(txpkg PROPERTIES OUTPUT_NAME "txpkg")
set_target_properties(txpkg PROPERTIES PREFIX "lib" SUFFIX ".so")

# GNU extensions and header includes
target_compile_definitions(txpkg PRIVATE _GNU_SOURCE)
target_include_directories(txpkg PRIVATE tx-pkg tx-pkg/commands tx-pkg/vendor)

# Link sqlite3 and other libs
target_link_libraries(
        txpkg
        m
        ${log-lib}
        ${android-lib}
)

