#!/system/bin/sh
#######################################################################################
# APatch Boot Image Patcher
#######################################################################################
#
# Usage: boot_patch.sh <superkey> <bootimage> <flash_to_device> [ARGS_PASS_TO_KPTOOLS]
#
#######################################################################################

ARCH=$(getprop ro.product.cpu.abi)

# Load utility functions
. ./util_functions.sh

echo "****************************"
echo " APatch Boot Image Patcher"
echo "****************************"

SUPERKEY="$1"
BOOTIMAGE="$2"
FLASH_TO_DEVICE="$3"
shift 3

[ -z "$SUPERKEY" ] && { >&2 echo "- SuperKey empty!"; exit 1; }
[ -e "$BOOTIMAGE" ] || { >&2 echo "- $BOOTIMAGE does not exist!"; exit 1; }
[ -f kpimg ] || { >&2 echo "- kpimg not found!"; exit 1; }

# Check for dependencies
command -v ./kptools >/dev/null 2>&1 || { >&2 echo "- Command kptools not found!"; exit 1; }

if [ ! -f kernel ]; then
  echo "- Unpacking boot image"
  set -x
  ./kptools unpack "$BOOTIMAGE"
  patch_rc=$?
  set +x
  if [ $patch_rc -ne 0 ]; then
    >&2 echo "- Unpack error: $patch_rc"
    exit $patch_rc
  fi
fi

if [ ! "$(./kptools -i kernel -f | grep CONFIG_KALLSYMS=y)" ]; then
  >&2 echo "- Patcher has aborted!"
  >&2 echo "- KernelPatch requires CONFIG_KALLSYMS to be enabled."
  exit 1
fi

if [ "$(./kptools -i kernel -l | grep patched=false)" ]; then
  echo "- Backing up boot.img"
  cp "$BOOTIMAGE" "ori.img" >/dev/null 2>&1
fi

mv kernel kernel.ori

echo "- Patching kernel"

set -x
./kptools -p -i kernel.ori -S "$SUPERKEY" -k kpimg -o kernel "$@"
patch_rc=$?
set +x

if [ $patch_rc -ne 0 ]; then
  >&2 echo "- Patch kernel error: $patch_rc"
  exit $patch_rc
fi

echo "- Repacking boot image"
./kptools repack "$BOOTIMAGE"
repack_rc=$?

if [ ! "$(./kptools -i kernel.ori -f | grep CONFIG_KALLSYMS_ALL=y)" ]; then
  echo "- Detected CONFIG_KALLSYMS_ALL is not set!"
  echo "- Patched, but your device might not boot. Keep an original boot.img backup."
fi

if [ $repack_rc -ne 0 ]; then
  >&2 echo "- Repack error: $repack_rc"
  exit $repack_rc
fi

if [ "$FLASH_TO_DEVICE" = "true" ]; then
  if [ -b "$BOOTIMAGE" ] || [ -c "$BOOTIMAGE" ]; then
    if [ -f "new-boot.img" ]; then
      echo "- Flashing new boot image"
      flash_image new-boot.img "$BOOTIMAGE"
      flash_rc=$?
      if [ $flash_rc -ne 0 ]; then
        >&2 echo "- Flash error: $flash_rc"
        exit $flash_rc
      fi
    fi
  fi
  echo "- Successfully Flashed!"
else
  echo "- Successfully Patched!"
fi
