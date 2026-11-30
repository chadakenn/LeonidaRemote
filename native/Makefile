HOST_CC ?= cc
BUILD := build
WARN := -std=c11 -Wall -Wextra -Werror -O2
.PHONY: host ps5 clean test
host: $(BUILD)/probe-host
$(BUILD):
	mkdir -p $@
$(BUILD)/probe-host: probe.c | $(BUILD)
	$(HOST_CC) $(WARN) $< -o $@
ps5: | $(BUILD)
	test -x "$(PS5_PAYLOAD_SDK)/bin/prospero-clang"
	"$(PS5_PAYLOAD_SDK)/bin/prospero-clang" $(WARN) -Dmain=probe_main -c probe.c -o $(BUILD)/probe-ps5.o
	"$(PS5_PAYLOAD_SDK)/bin/prospero-clang" $(WARN) console_main.c $(BUILD)/probe-ps5.o -o $(BUILD)/LeonidaRemote-probe.elf
	test -s $(BUILD)/LeonidaRemote-probe.elf
test: host
	python3 test_probe.py
clean:
	rm -rf $(BUILD)
