#!/bin/bash
# Uninstalls CPU Builder: deletes your saved progress and settings, then deletes the app.
# This script ships inside the installed app, in <name>.app/Contents/app/resources.

script_dir=$(cd "$(dirname "$0")" && pwd)
bundle=$(cd "$script_dir/../../.." && pwd)
launcher="$bundle/Contents/MacOS/cpu-builder"

case "$bundle" in
    *.app) ;;
    *)
        echo "This script is not inside a CPU Builder app, so it will not delete anything."
        exit 1
        ;;
esac
if [ ! -f "$launcher" ]; then
    echo "Could not find the CPU Builder program at $launcher, so it will not delete anything."
    exit 1
fi

status=0

echo "Deleting your saved progress and settings..."
if ! "$launcher" --delete-user-data; then
    echo "Warning: could not delete all of your saved progress and settings."
    status=1
fi

cd /

echo "Removing the CPU Builder app..."
if ! rm -rf "$bundle" 2>/dev/null; then
    echo "Permission needed. You may be asked for your password."
    sudo rm -rf "$bundle" || status=2
fi

if [ "$status" -eq 0 ]; then
    echo "CPU Builder was removed."
elif [ "$status" -eq 1 ]; then
    echo "CPU Builder was removed, but some saved progress or settings were left behind."
else
    echo "CPU Builder could not be removed. Drag it to the Trash yourself."
fi
[ "$status" -eq 0 ] || exit 1
