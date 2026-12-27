# RootGuardK - KPM cho APatch / KernelPatch
# Cần: mã nguồn KernelPatch (KP_DIR) và Arm GNU Toolchain aarch64-none-elf 12.2.rel1 trong PATH.
#   make KP_DIR=/đường/dẫn/KernelPatch
MYKPM_VERSION := 0.24.10
ifndef KP_DIR
$(error Hãy đặt KP_DIR=<thư mục mã nguồn KernelPatch>)
endif
TARGET_COMPILE ?= aarch64-none-elf-
CC := $(TARGET_COMPILE)gcc
CFLAGS = -Wall -O2 -mgeneral-regs-only -ffixed-x18 -fno-PIC -fno-asynchronous-unwind-tables -fno-stack-protector -fno-common -mno-outline-atomics -fno-tree-loop-distribute-patterns -DMYKPM_VERSION=\"$(MYKPM_VERSION)\"
INCLUDE_DIRS := . include patch/include linux/include linux/arch/arm64/include linux/tools/arch/arm64/include
INCLUDE_FLAGS := $(foreach dir,$(INCLUDE_DIRS),-I$(KP_DIR)/kernel/$(dir))
.RECIPEPREFIX := >
all: RootGuardK.kpm
RootGuardK.kpm: rootguardk.o
> $(CC) -r -o $@ $^
> @! $(TARGET_COMPILE)nm -u $@ | grep -wE 'mem(set|cpy|move|cmp)' || { echo "KernelPatch không có các hàm trên: KPM sẽ không nạp được (mã -2)"; rm -f $@; exit 1; }
%.o: %.c Makefile
> $(CC) $(CFLAGS) $(INCLUDE_FLAGS) -c -o $@ $<
clean:
> rm -f *.kpm *.o
