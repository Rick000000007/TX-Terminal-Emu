#ifndef TX_DYNAMIC_PATHS_H
#define TX_DYNAMIC_PATHS_H

const char* get_tx_prefix(void);
const char* get_tx_prefix_bin(void);
const char* get_tx_prefix_lib(void);
const char* get_tx_prefix_share(void);
const char* get_tx_prefix_etc(void);
const char* get_tx_root(void);
const char* get_tx_var_dir(void);
const char* get_tx_lib_dir(void);
const char* get_tx_db_file(void);
const char* get_tx_cache_dir(void);
const char* get_tx_pkg_cache(void);
const char* get_tx_extract_dir(void);
const char* get_tx_lock_dir(void);
const char* get_tx_lock_file(void);
const char* get_tx_backup_dir(void);
const char* get_tx_journal_dir(void);
const char* get_tx_config_file(void);
const char* get_tx_etc_dir(void);
const char* get_tx_repo_config(void);
const char* get_tx_pkg_backup(void);

#endif /* TX_DYNAMIC_PATHS_H */
