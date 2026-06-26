#!/system/bin/sh

tx_main() {
    if [ -f "$PREFIX/lib/tx/tx" ] && sh "$PREFIX/lib/tx/tx" version >/dev/null 2>&1; then
        . "$PREFIX/lib/tx/tx" "$@"
    else
        echo -e "\e[1;33mWarning:\e[0m Main tx package manager is missing or corrupted."
        echo "Attempting automatic recovery..."
        if [ -f "$PREFIX/share/tx-pkg/recovery/tx" ]; then
            cp -a "$PREFIX/share/tx-pkg/recovery/"* "$PREFIX/lib/tx/" 2>/dev/null
            if [ -f "$PREFIX/lib/tx/tx" ] && sh "$PREFIX/lib/tx/tx" version >/dev/null 2>&1; then
                echo -e "\e[1;32mRecovery successful.\e[0m"
                . "$PREFIX/lib/tx/tx" "$@"
            else
                echo -e "\e[1;31mRecovery failed.\e[0m Running from recovery directly."
                . "$PREFIX/share/tx-pkg/recovery/tx" "$@"
            fi
        else
            echo -e "\e[1;31mCritical Error:\e[0m Recovery copy not found."
            return 1
        fi
    fi
}

tx() {
    tx_main "$@"
}

pkg() {
    tx_main "$@"
}

apt() {
    tx_main "$@"
}

about() {
    . "$PREFIX/lib/tx/about"
}

help() {
    . "$PREFIX/lib/tx/help"
}

repo() {
    . "$PREFIX/lib/tx/repo"
}

storage() {
    . "$PREFIX/lib/tx/storage"
}
