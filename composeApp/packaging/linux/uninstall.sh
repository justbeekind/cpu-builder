#!/bin/sh
# Uninstalls CPU Builder: deletes your saved progress and settings, then removes the program.
# This script ships inside the installed app, in <install folder>/lib/app/resources.

script_dir=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$script_dir/../../.." && pwd)

if [ "$(id -u)" -eq 0 ]; then
    echo "Do not run this script as root or with sudo."
    echo "Run it as yourself, because the saved progress to delete is in your own home folder."
    echo "The script asks for your password when it needs it."
    exit 1
fi

status=0

echo "Deleting your saved progress and settings..."
if ! "$root/bin/cpu-builder" --delete-user-data; then
    echo "Could not delete all of your saved progress and settings."
    status=1
fi

cd /

echo "Removing the CPU Builder program..."
if command -v apt-get >/dev/null 2>&1; then
    sudo apt-get remove -y cpu-builder || status=2
else
    sudo dpkg -r cpu-builder || status=2
fi

if [ "$status" -eq 0 ]; then
    echo "CPU Builder was removed."
elif [ "$status" -eq 1 ]; then
    echo "CPU Builder was removed, but some saved progress or settings were left behind."
else
    echo "CPU Builder could not be removed. Try again, or remove the package 'cpu-builder' yourself."
fi
[ "$status" -eq 0 ] || exit 1
