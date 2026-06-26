#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>
#include <limits.h>

static char g_prefix[PATH_MAX] = "";
static char g_prefix_bin[PATH_MAX] = "";
static char g_prefix_lib[PATH_MAX] = "";
static char g_prefix_share[PATH_MAX] = "";
static char g_prefix_etc[PATH_MAX] = "";
static char g_root[PATH_MAX] = "";
static char g_var_dir[PATH_MAX] = "";
static char g_lib_dir[PATH_MAX] = "";
static char g_db_file[PATH_MAX] = "";
static char g_cache_dir[PATH_MAX] = "";
static char g_pkg_cache[PATH_MAX] = "";
static char g_extract_dir[PATH_MAX] = "";
static char g_lock_dir[PATH_MAX] = "";
static char g_lock_file[PATH_MAX] = "";
static char g_backup_dir[PATH_MAX] = "";
static char g_journal_dir[PATH_MAX] = "";
static char g_config_file[PATH_MAX] = "";
static char g_etc_dir[PATH_MAX] = "";
static char g_repo_config[PATH_MAX] = "";
static char g_pkg_backup[PATH_MAX] = "";

static pthread_once_t g_init_once = PTHREAD_ONCE_INIT;

static void init_paths(void) {
    const char *prefix_env = getenv("PREFIX");
    if (prefix_env && strlen(prefix_env) > 0) {
        snprintf(g_prefix, sizeof(g_prefix), "%s", prefix_env);
    } else {
        snprintf(g_prefix, sizeof(g_prefix), "/data/data/com.termux/files/usr");
    }

    snprintf(g_prefix_bin, sizeof(g_prefix_bin), "%s/bin", g_prefix);
    snprintf(g_prefix_lib, sizeof(g_prefix_lib), "%s/lib", g_prefix);
    snprintf(g_prefix_share, sizeof(g_prefix_share), "%s/share", g_prefix);
    snprintf(g_prefix_etc, sizeof(g_prefix_etc), "%s/etc", g_prefix);

    const char *home_env = getenv("HOME");
    if (home_env && strlen(home_env) > 0) {
        snprintf(g_root, sizeof(g_root), "%s/.tx", home_env);
    } else {
        snprintf(g_root, sizeof(g_root), "/data/data/com.termux/files/home/.tx");
    }

    snprintf(g_var_dir, sizeof(g_var_dir), "%s/var", g_root);
    snprintf(g_lib_dir, sizeof(g_lib_dir), "%s/lib/txpkg", g_var_dir);
    snprintf(g_db_file, sizeof(g_db_file), "%s/txpkg.db", g_lib_dir);
    snprintf(g_cache_dir, sizeof(g_cache_dir), "%s/.cache/tx-pkg", g_root);
    snprintf(g_pkg_cache, sizeof(g_pkg_cache), "%s/packages", g_cache_dir);
    snprintf(g_extract_dir, sizeof(g_extract_dir), "%s/extract", g_cache_dir);
    snprintf(g_lock_dir, sizeof(g_lock_dir), "%s/run", g_var_dir);
    snprintf(g_lock_file, sizeof(g_lock_file), "%s/txpkg.lock", g_lock_dir);
    snprintf(g_backup_dir, sizeof(g_backup_dir), "%s/backup/txpkg", g_var_dir);
    snprintf(g_journal_dir, sizeof(g_journal_dir), "%s/journal/txpkg", g_var_dir);
    snprintf(g_etc_dir, sizeof(g_etc_dir), "%s/etc/txpkg", g_root);
    snprintf(g_config_file, sizeof(g_config_file), "%s/txpkg.conf", g_etc_dir);
    snprintf(g_repo_config, sizeof(g_repo_config), "%s/repositories.conf", g_etc_dir);
    snprintf(g_pkg_backup, sizeof(g_pkg_backup), "%s/lib/txpkg/pkg.backup", g_var_dir);
}

const char* get_tx_pkg_backup(void) { pthread_once(&g_init_once, init_paths); return g_pkg_backup; }

const char* get_tx_prefix(void) { pthread_once(&g_init_once, init_paths); return g_prefix; }
const char* get_tx_prefix_bin(void) { pthread_once(&g_init_once, init_paths); return g_prefix_bin; }
const char* get_tx_prefix_lib(void) { pthread_once(&g_init_once, init_paths); return g_prefix_lib; }
const char* get_tx_prefix_share(void) { pthread_once(&g_init_once, init_paths); return g_prefix_share; }
const char* get_tx_prefix_etc(void) { pthread_once(&g_init_once, init_paths); return g_prefix_etc; }
const char* get_tx_root(void) { pthread_once(&g_init_once, init_paths); return g_root; }
const char* get_tx_var_dir(void) { pthread_once(&g_init_once, init_paths); return g_var_dir; }
const char* get_tx_lib_dir(void) { pthread_once(&g_init_once, init_paths); return g_lib_dir; }
const char* get_tx_db_file(void) { pthread_once(&g_init_once, init_paths); return g_db_file; }
const char* get_tx_cache_dir(void) { pthread_once(&g_init_once, init_paths); return g_cache_dir; }
const char* get_tx_pkg_cache(void) { pthread_once(&g_init_once, init_paths); return g_pkg_cache; }
const char* get_tx_extract_dir(void) { pthread_once(&g_init_once, init_paths); return g_extract_dir; }
const char* get_tx_lock_dir(void) { pthread_once(&g_init_once, init_paths); return g_lock_dir; }
const char* get_tx_lock_file(void) { pthread_once(&g_init_once, init_paths); return g_lock_file; }
const char* get_tx_backup_dir(void) { pthread_once(&g_init_once, init_paths); return g_backup_dir; }
const char* get_tx_journal_dir(void) { pthread_once(&g_init_once, init_paths); return g_journal_dir; }
const char* get_tx_config_file(void) { pthread_once(&g_init_once, init_paths); return g_config_file; }
const char* get_tx_etc_dir(void) { pthread_once(&g_init_once, init_paths); return g_etc_dir; }
const char* get_tx_repo_config(void) { pthread_once(&g_init_once, init_paths); return g_repo_config; }
