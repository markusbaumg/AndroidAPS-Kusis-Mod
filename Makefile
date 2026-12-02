# KUSI: build and install helper for the AAPS 4 + AutoISF line. Additive: no core build file is edited.
# Signing and version code are injected on the command line; the keystore stays in ~/dev/androidkey.
# Device serials are private: they come from a device file outside the repository (`make secrets-setup`), never from
# this file. `make hooks` installs the push guard that refuses a push carrying a serial, key or password.
KUSI_ROOT    := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
KUSI_CONFIG  ?= $(HOME)/.config/kusi
KUSI_DEVICES ?= $(KUSI_CONFIG)/devices.mk
-include $(KUSI_DEVICES)
# Alternative to the linked file: a gitignored local.mk in the work tree, e.g. LOOP_SERIAL := <serial>
-include $(KUSI_ROOT)local.mk

SDK       := $(shell sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null)
ADB       ?= $(or $(shell command -v adb),$(SDK)/platform-tools/adb)
APKSIGNER ?= $(lastword $(sort $(wildcard $(SDK)/build-tools/*/apksigner)))
AAPT2     ?= $(lastword $(sort $(wildcard $(SDK)/build-tools/*/aapt2)))
KEYPROPS  := $(HOME)/dev/androidkey/keystore.properties
JDK21     ?= $(lastword $(sort $(wildcard $(HOME)/.gradle/jdks/jdk-21*/Contents/Home)))
DIST      := dist
PKG       := info.nightscout.androidaps
CERT      := 6ff302f5638b25502a0434554b64099ff735380d914a279857dfd2bbcd4b166b

# Above the 1500 of every 3.4 build: Android then refuses a 3.4 APK over migrated 4.x data
# (that install would wipe the database with the loop closed). Raise it for each build that is installed.
VERSION_CODE ?= 1600

# The loop phone (its ro.serialno), from the private device file. Install targets refuse it unless LOOP_PHONE=yes is
# given. Fail-safe: without the file (LOOP_SERIAL empty), or with a value that is not a plain serial (letters and
# digits only, so a left-over placeholder like <serial> does not count), every phone counts as the loop phone.
LOOP_SERIAL ?=
_ALNUM := a b c d e f g h i j k l m n o p q r s t u v w x y z A B C D E F G H I J K L M N O P Q R S T U V W X Y Z 0 1 2 3 4 5 6 7 8 9
_strip_alnum = $(if $(2),$(call _strip_alnum,$(subst $(firstword $(2)),,$(1)),$(wordlist 2,$(words $(2)),$(2))),$(1))
LOOP_SERIAL_OK := $(if $(filter 1,$(words $(LOOP_SERIAL))),$(if $(call _strip_alnum,$(LOOP_SERIAL),$(_ALNUM)),,yes))
# DEVICE=<adb serial> of the test phone or watch (see `adb devices`).
DEVICE ?=

# The signing values are read by the recipe's shell when it runs (a $$(...) command substitution), never by make
# itself, so `make -n` prints only the sed command and not the passwords. Use them inside double quotes.
prop = $$(sed -n 's/^$(1)=//p' '$(KEYPROPS)')

.PHONY: build build-client verify install-phone install-watch install-client test-aps clean upstream-status

GRADLE_ARGS = -Porg.gradle.java.installations.paths=$(JDK21) \
	-I kusi/version-code.init.gradle -PkusiVersionCode=$(VERSION_CODE) \
	-Pandroid.injected.signing.store.file="$(call prop,storeFile)" \
	-Pandroid.injected.signing.store.password="$(call prop,storePassword)" \
	-Pandroid.injected.signing.key.alias="$(call prop,keyAlias)" \
	-Pandroid.injected.signing.key.password="$(call prop,keyPassword)"
CLIENT_PKG := info.nightscout.aapsclient

# AAPSClient for a second phone (follower with remote control). Own package, so it never replaces AAPS.
build-client:
	@test -n "$(JDK21)" || { echo "No JDK 21 under ~/.gradle/jdks"; exit 1; }
	@echo "gradlew :app:assembleAapsclientRelease (versionCode $(VERSION_CODE), signing injected)"
	@./gradlew :app:assembleAapsclientRelease $(GRADLE_ARGS)
	mkdir -p $(DIST)
	cp app/build/outputs/apk/aapsclient/release/app-aapsclient-release.apk $(DIST)/
	@a=$(DIST)/app-aapsclient-release.apk; \
		c=$$($(APKSIGNER) verify --print-certs $$a 2>/dev/null | sed -n 's/.*certificate SHA-256 digest: //p' | head -1); \
		b=$$($(AAPT2) dump badging $$a | sed -n "s/^package: name='\([^']*\)' versionCode='\([^']*\)' versionName='\([^']*\)'.*/\1 code=\2 name=\3/p"); \
		echo "$$a"; echo "  cert $$c"; echo "  $$b"; \
		[ "$$c" = "$(CERT)" ] || { echo "  WRONG CERTIFICATE"; exit 1; }; \
		case "$$b" in "$(CLIENT_PKG) code=$(VERSION_CODE) "*) ;; *) echo "  UNEXPECTED PACKAGE OR VERSION CODE"; exit 1;; esac

# The client is a follower app; it may go on any phone, but an explicit DEVICE is still required.
install-client:
	@test -n "$(DEVICE)" || { echo "Give DEVICE=<adb serial>"; exit 1; }
	$(ADB) -s $(DEVICE) install -r $(DIST)/app-aapsclient-release.apk

build:
	@test -n "$(JDK21)" || { echo "No JDK 21 under ~/.gradle/jdks"; exit 1; }
	@test -f $(KEYPROPS) || { echo "Missing $(KEYPROPS)"; exit 1; }
	rm -rf $(DIST)
	@echo "gradlew :app:assembleFullRelease :wear:assembleFullRelease (versionCode $(VERSION_CODE), signing injected)"
	@./gradlew :app:assembleFullRelease :wear:assembleFullRelease \
		-Porg.gradle.java.installations.paths=$(JDK21) \
		-I kusi/version-code.init.gradle -PkusiVersionCode=$(VERSION_CODE) \
		-Pandroid.injected.signing.store.file="$(call prop,storeFile)" \
		-Pandroid.injected.signing.store.password="$(call prop,storePassword)" \
		-Pandroid.injected.signing.key.alias="$(call prop,keyAlias)" \
		-Pandroid.injected.signing.key.password="$(call prop,keyPassword)"
	mkdir -p $(DIST)
	cp app/build/outputs/apk/full/release/app-full-release.apk $(DIST)/
	cp wear/build/outputs/apk/full/release/wear-full-release.apk $(DIST)/
	@$(MAKE) --no-print-directory verify

# Fails unless both APKs carry our certificate, package and the expected version code.
verify:
	@for a in $(DIST)/app-full-release.apk $(DIST)/wear-full-release.apk; do \
		c=$$($(APKSIGNER) verify --print-certs $$a | sed -n 's/.*certificate SHA-256 digest: //p' | head -1); \
		b=$$($(AAPT2) dump badging $$a | sed -n "s/^package: name='\([^']*\)' versionCode='\([^']*\)' versionName='\([^']*\)'.*/\1 code=\2 name=\3/p"); \
		echo "$$a"; echo "  cert $$c"; echo "  $$b  sha256 $$(shasum -a 256 $$a | cut -c1-16)"; \
		[ "$$c" = "$(CERT)" ] || { echo "  WRONG CERTIFICATE"; exit 1; }; \
		case "$$b" in "$(PKG) code=$(VERSION_CODE) "*) ;; *) echo "  UNEXPECTED PACKAGE OR VERSION CODE"; exit 1;; esac; \
	done

# $(1) APK, $(2) phone|watch. Phone and wear APK share package and certificate, so Android would accept either one on
# either device: the target is checked by its hardware type, and the loop phone by its real serial (wireless serials
# like adb-<serial>-xxxx._adb-tls-connect._tcp never equal LOOP_SERIAL).
define guarded_install
	@test -n "$(DEVICE)" || { echo "Give DEVICE=<adb serial>"; exit 1; }
	@if [ "$(2)" = phone ] && [ -z "$(LOOP_SERIAL_OK)" ] && [ "$(LOOP_PHONE)" != "yes" ]; then \
		echo "No usable LOOP_SERIAL: the private device file $(KUSI_DEVICES) is missing or empty, or its LOOP_SERIAL is"; \
		echo "not a plain serial (letters and digits only), so every phone counts as the loop phone."; \
		echo "Refused without LOOP_PHONE=yes (owner go-ahead)."; \
		echo "Set it up: make secrets-setup (see docs/kusi/HOW_IT_IS_BUILT.md) or put the real serial in local.mk."; \
		exit 1; fi
	@serial=$$($(ADB) -s "$(DEVICE)" shell getprop ro.serialno 2>/dev/null | tr -d '\r'); \
		test -n "$$serial" || { echo "$(DEVICE) is not reachable"; exit 1; }; \
		if [ "$$serial" = "$(LOOP_SERIAL)" ] && [ "$(LOOP_PHONE)" != "yes" ]; then \
			echo "$(DEVICE) is the loop phone. Refused without LOOP_PHONE=yes (owner go-ahead)."; exit 1; fi; \
		w=$$($(ADB) -s "$(DEVICE)" shell pm has-feature android.hardware.type.watch 2>/dev/null | tr -d '\r'); \
		case "$(2):$$w" in watch:true|phone:false) ;; \
			*) echo "$(DEVICE) is not a $(2) (android.hardware.type.watch=$$w). Refused."; exit 1;; esac
	@$(MAKE) --no-print-directory verify
	@echo "installed on $(DEVICE): $$($(ADB) -s "$(DEVICE)" shell dumpsys package $(PKG) | grep -m2 -E 'versionCode|versionName' | tr -s ' ' | tr '\n' ' ')"
	$(ADB) -s "$(DEVICE)" install -r $(1)
endef

install-phone:
	$(call guarded_install,$(DIST)/app-full-release.apk,phone)

install-watch:
	$(call guarded_install,$(DIST)/wear-full-release.apk,watch)

# Unit tests of the dosing module only. Never run the whole test suite on this Mac.
test-aps:
	./gradlew :plugins:aps:testAndroidHostTest -Porg.gradle.java.installations.paths=$(JDK21)

clean:
	rm -rf $(DIST)

# ---------------------------------------------------------------------------------------------------------------
# KUSI: test app. "AAPS 4 Test" (info.nightscout.androidaps.kusi4test): the 4.x app with the virtual pump only, to run
# next to the real AAPS on the loop phone. Built by kusi/testapp/kusi4test.init.gradle, see kusi/testapp/README.md.
# GRADLEW can be the lock wrapper of the worktrees: make build-test GRADLEW=../gradle-locked.sh
GRADLEW    ?= ./gradlew
TEST_PKG   := info.nightscout.androidaps.kusi4test
TEST_INIT  := kusi/testapp/kusi4test.init.gradle
TEST_DIST  := build/kusi4test-dist
TEST_APK   := $(TEST_DIST)/aaps4test-full-release.apk
TEST_OUT   := app/build/kusi4test/outputs/apk/full/release/app-full-release.apk
# Must not be in the test APK: what reaches the pod, SMS, the watch, Tidepool, Open Humans or Garmin, and every widget
# except the kusi home widget, which the test build marks TEST and which cannot start a treatment
TEST_FORBIDDEN := android.permission.BLUETOOTH_CONNECT android.permission.BLUETOOTH_SCAN android.permission.SEND_SMS \
	android.permission.RECEIVE_SMS app.aaps.weardata.permission app.aaps.widgetbolus app.aaps.widgetwizard \
	SmsReceiver DataLayerListenerServiceMobile WearDataReceiver OHLoginActivity RedirectUriReceiverActivity AuthFlowIn \
	IQGarminBindingService \
	app.aaps.ui.widget.BgGraphWidget \
	app.aaps.ui.widget.CompactBgWidget app.aaps.ui.widget.GlucoseCircleWidget app.aaps.ui.widget.SmallWidget \
	'"app.aaps.ui.widget.Widget"'

.PHONY: build-test verify-test install-test

build-test:
	@test -n "$(JDK21)" || { echo "No JDK 21 under ~/.gradle/jdks"; exit 1; }
	@test -f $(KEYPROPS) || { echo "Missing $(KEYPROPS)"; exit 1; }
	@echo "$(GRADLEW) -I $(TEST_INIT) :app:assembleFullRelease (versionCode $(VERSION_CODE), signing injected)"
	@$(GRADLEW) -I $(TEST_INIT) :app:assembleFullRelease -Pkusi.widget.quickBolus=true $(GRADLE_ARGS)
	rm -rf $(TEST_DIST)
	mkdir -p $(TEST_DIST)
	cp $(TEST_OUT) $(TEST_APK)
	@$(MAKE) --no-print-directory verify-test

# Fails unless the APK is the test package with our certificate, its own log folder and none of the forbidden parts.
# Driver check: any class under app/aaps/pump/ other than the virtual pump, and anything under info/nightscout/
# (comboctl and the combo driver) fails. The real 4.x APK has 17 such packages (common and utils of the drivers
# included), the test APK only app/aaps/pump/virtual.
verify-test:
	@a=$(TEST_APK); \
		c=$$($(APKSIGNER) verify --print-certs $$a | sed -n 's/.*certificate SHA-256 digest: //p' | head -1); \
		b=$$($(AAPT2) dump badging $$a | sed -n "s/^package: name='\([^']*\)' versionCode='\([^']*\)' versionName='\([^']*\)'.*/\1 code=\2 name=\3/p"); \
		l=$$($(AAPT2) dump badging $$a | sed -n "s/^application-label:'\(.*\)'/\1/p"); \
		echo "$$a"; echo "  cert $$c"; echo "  $$b  label '$$l'"; \
		echo "  size $$(wc -c < $$a | tr -d ' ') bytes  sha256 $$(shasum -a 256 $$a | cut -c1-16)"; \
		[ "$$c" = "$(CERT)" ] || { echo "  WRONG CERTIFICATE"; exit 1; }; \
		case "$$b" in "$(TEST_PKG) code=$(VERSION_CODE) "*-kusi4test) ;; *) echo "  UNEXPECTED PACKAGE, VERSION CODE OR NAME"; exit 1;; esac; \
		[ "$$l" = "AAPS 4 Test" ] || { echo "  UNEXPECTED APP NAME"; exit 1; }; \
		m=$$($(AAPT2) dump xmltree --file AndroidManifest.xml $$a); \
		for f in $(TEST_FORBIDDEN); do \
			if echo "$$m" | grep -q -F "$$f"; then echo "  FORBIDDEN IN MANIFEST: $$f"; exit 1; fi; done; \
		echo "$$m" | grep -q 'kusi4test.early' || { echo "  KusiTestEarlyInit missing"; exit 1; }; \
		g=$$(unzip -p $$a assets/logback.xml); \
		echo "$$g" | grep -q 'Documents/aapsLogs_kusi4test"' || { echo "  LOG FOLDER IS NOT aapsLogs_kusi4test"; exit 1; }; \
		if echo "$$g" | grep -q 'Documents/aapsLogs"'; then echo "  LOGS GO TO THE REAL APP'S FOLDER"; exit 1; fi; \
		d=$$(unzip -Z1 $$a 'classes*.dex' | tr '\n' ' '); \
		p=$$(for x in $$d; do unzip -p $$a $$x | LC_ALL=C grep -a -o -E 'L(app/aaps/pump|info/nightscout)/[A-Za-z0-9_]+/'; done | sort -u | grep -v -x 'Lapp/aaps/pump/virtual/' | tr '\n' ' '); \
		[ -z "$$p" ] || { echo "  PUMP DRIVER CLASSES IN APK: $$p"; exit 1; }; \
		for x in $$d; do unzip -p $$a $$x | LC_ALL=C grep -a -q 'Lapp/aaps/kusi/testapp/KusiTestInterlock;' && ok=1; done; \
		[ -n "$$ok" ] || { echo "  KusiTestInterlock missing"; exit 1; }; \
		echo "  test package, own log folder, no pump driver, no Bluetooth, SMS or wear parts; only the TEST-marked home widget: OK"

# The test app goes next to the real AAPS (own package, nothing replaced). A phone that is the loop phone (its serial,
# however adb names it: USB serial, ip:port or adb-<serial>-xxxx._adb-tls-connect._tcp) or that has the real AAPS
# installed needs LOOP_PHONE=yes. Fails closed: a device whose serial cannot be read is refused, and without the private
# device file (LOOP_SERIAL empty or not a plain serial) every phone counts as the loop phone.
install-test:
	@test -n "$(DEVICE)" || { echo "Give DEVICE=<adb serial>"; exit 1; }
	@if [ -z "$(LOOP_SERIAL_OK)" ] && [ "$(LOOP_PHONE)" != "yes" ]; then \
		echo "No usable LOOP_SERIAL: the private device file $(KUSI_DEVICES) is missing or empty, or its LOOP_SERIAL is"; \
		echo "not a plain serial (letters and digits only), so every phone counts as the loop phone."; \
		echo "Refused without LOOP_PHONE=yes (owner go-ahead)."; \
		echo "Set it up: make secrets-setup (see docs/kusi/HOW_IT_IS_BUILT.md) or put the real serial in local.mk."; \
		exit 1; fi
	@if [ "$(DEVICE)" = "$(LOOP_SERIAL)" ] && [ "$(LOOP_PHONE)" != "yes" ]; then \
		echo "$(DEVICE) is the loop phone. Refused without LOOP_PHONE=yes (owner go-ahead)."; exit 1; fi
	@s=$$($(ADB) -s $(DEVICE) shell getprop ro.serialno 2>/dev/null | tr -d '\r'); \
		r=$$($(ADB) -s $(DEVICE) shell pm list packages $(PKG) 2>/dev/null | tr -d '\r' | grep -x "package:$(PKG)"); \
		[ -n "$$s" ] || { echo "Cannot read the serial of $(DEVICE). Refused."; exit 1; }; \
		if { [ "$$s" = "$(LOOP_SERIAL)" ] || [ -n "$$r" ]; } && [ "$(LOOP_PHONE)" != "yes" ]; then \
			echo "$(DEVICE) (serial $$s) is the loop phone or has the real AAPS installed. Refused without LOOP_PHONE=yes (owner go-ahead)."; exit 1; fi; \
		if [ -n "$$r" ]; then h=installed; else h="not installed"; fi; \
		echo "$(DEVICE): serial $$s, real AAPS $$h"
	@$(MAKE) --no-print-directory verify-test
	@echo "real AAPS on $(DEVICE): $$($(ADB) -s $(DEVICE) shell dumpsys package $(PKG) | grep -m2 -E 'versionCode|versionName' | tr -s ' ' | tr '\n' ' ')"
	@echo "test app on $(DEVICE):  $$($(ADB) -s $(DEVICE) shell dumpsys package $(TEST_PKG) | grep -m2 -E 'versionCode|versionName' | tr -s ' ' | tr '\n' ' ')"
	@r=$$($(ADB) -s $(DEVICE) shell pm list packages $(PKG) | tr -d '\r' | grep -x "package:$(PKG)"); \
		$(ADB) -s $(DEVICE) install -r $(TEST_APK) || exit 1; \
		[ -z "$$r" ] && exit 0; \
		$(ADB) -s $(DEVICE) shell pm list packages $(PKG) | tr -d '\r' | grep -q -x "package:$(PKG)" && echo "real AAPS still installed: OK" || { echo "REAL AAPS NOT FOUND on $(DEVICE)"; exit 1; }

upstream-status:
	@echo "AutoISF port (blaqone):"
	@git ls-remote --heads https://github.com/blaqone/AAPS-autoISF.git aaps4-autoisf aaps4-autoisf-dev | cut -c1-10,41-
	@echo "pinned: $$(git rev-parse --short mirror/blaqone-aaps4-autoisf 2>/dev/null)"
	@echo "nightscout AAPS 4 tags:"
	@git ls-remote --tags https://github.com/nightscout/AndroidAPS.git | awk '{print $$2}' | sed 's|refs/tags/||' | grep -E '^4\.' | grep -v '\^{}' | sort -V | tail -5
	@echo "AutoISF fork (T-o-b-i-a-s) branches on 4.x:"
	@git ls-remote --heads https://github.com/T-o-b-i-a-s/AndroidAPS.git | awk '{print $$2}' | sed 's|refs/heads/||' | grep -E '^4\.' || echo "  none"

# ---------------------------------------------------------------------------------------------------------------
# KUSI: private device file and push guard. See docs/kusi/HOW_IT_IS_BUILT.md, "Private device file and push guard".
# The private values (devices.mk with LOOP_SERIAL, deny.txt with the serials) live in a private vault repository, in
# a folder named like this repository. secrets-setup links them into $(KUSI_CONFIG); it prints paths, never contents.
ENV_VAULT  ?= $(firstword $(wildcard $(HOME)/dev/env-vault $(HOME)/env-vault))
VAULT_DIR   = $(ENV_VAULT)/AndroidAPS-Kusis-Mod
GUARD_SRC  := $(KUSI_ROOT)kusi/tools/prepush-guard.sh
HOOK_SRC   := $(KUSI_ROOT)kusi/tools/pre-push.hook
GUARD_COPY  = $(KUSI_CONFIG)/prepush-guard.sh

.PHONY: secrets-setup hooks

secrets-setup:
	@test -n "$(ENV_VAULT)" && test -d "$(VAULT_DIR)" || { \
		echo "No vault folder '$(VAULT_DIR)'. Clone the private vault repository to ~/dev/env-vault"; \
		echo "or give ENV_VAULT=/path/to/vault (it needs AndroidAPS-Kusis-Mod/devices.mk and deny.txt)."; exit 1; }
	@mkdir -p "$(KUSI_CONFIG)" && chmod 700 "$(KUSI_CONFIG)"
	@for f in devices.mk deny.txt; do \
		src="$(VAULT_DIR)/$$f"; dst="$(KUSI_CONFIG)/$$f"; \
		test -f "$$src" || { echo "Missing $$src in the vault."; exit 1; }; \
		if [ -L "$$dst" ] && [ "$$(readlink "$$dst")" = "$$src" ]; then echo "already linked: $$dst -> $$src"; continue; fi; \
		if [ -e "$$dst" ] || [ -L "$$dst" ]; then \
			if [ -f "$$dst" ] && cmp -s "$$dst" "$$src"; then rm -f "$$dst"; \
			else echo "Refused: $$dst exists and is not the vault file $$src. Move it away first."; exit 1; fi; \
		fi; \
		ln -s "$$src" "$$dst" && echo "linked: $$dst -> $$src"; \
	done

# One pre-push hook in the common git dir guards every branch and worktree of this clone. It runs the guard copy in
# $(KUSI_CONFIG), so a branch without kusi/tools/prepush-guard.sh is guarded too. Run it again after the guard changes.
# Every other clone of the repository needs its own hook: make hooks HOOK_REPO=/path/to/that/clone
HOOK_REPO ?= $(KUSI_ROOT)
hooks:
	@test -f "$(GUARD_SRC)" && test -f "$(HOOK_SRC)" || { echo "Missing $(GUARD_SRC) or $(HOOK_SRC)"; exit 1; }
	@d=$$(git -C "$(HOOK_REPO)" rev-parse --path-format=absolute --git-common-dir) || exit 1; \
		hp=$$(git -C "$(HOOK_REPO)" config --get core.hooksPath); \
		[ -z "$$hp" ] || { echo "core.hooksPath is set ($$hp): git would not run $$d/hooks/pre-push. Refused."; exit 1; }; \
		h="$$d/hooks/pre-push"; \
		if [ -e "$$h" ] && ! grep -q 'KUSI push guard hook' "$$h"; then \
			echo "Refused: $$h exists and is not the KUSI hook. Merge it by hand."; exit 1; fi; \
		{ mkdir -p "$(KUSI_CONFIG)" "$$d/hooks" && chmod 700 "$(KUSI_CONFIG)" && \
		cp "$(GUARD_SRC)" "$(GUARD_COPY).tmp" && chmod 700 "$(GUARD_COPY).tmp" && mv -f "$(GUARD_COPY).tmp" "$(GUARD_COPY)" && \
		sed -e 's|@GUARD@|$(GUARD_COPY)|' -e 's|@DENY@|$(KUSI_CONFIG)/deny.txt|' "$(HOOK_SRC)" > "$$h.tmp" && \
		chmod 755 "$$h.tmp" && mv -f "$$h.tmp" "$$h"; } || { echo "Installing the hook failed."; exit 1; }; \
		echo "pre-push hook: $$h"; echo "guard copy:    $(GUARD_COPY)"; \
		test -e "$(KUSI_CONFIG)/deny.txt" || echo "No $(KUSI_CONFIG)/deny.txt yet: run make secrets-setup (the guard warns until then)."
