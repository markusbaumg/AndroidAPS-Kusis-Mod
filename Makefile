# KUSI: build and install helper for the AAPS 4 + AutoISF line. Additive: no core build file is edited.
# Signing and version code are injected on the command line; the keystore stays in ~/dev/androidkey.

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

# The loop phone. Install targets refuse it unless LOOP_PHONE=yes is given.
LOOP_SERIAL := RFCX20K8E0N
# DEVICE=<adb serial> of the test phone or watch (see `adb devices`).
DEVICE ?=

prop = $(shell sed -n 's/^$(1)=//p' $(KEYPROPS))

.PHONY: build build-client verify install-phone install-watch install-client test-aps clean upstream-status

GRADLE_ARGS = -Porg.gradle.java.installations.paths=$(JDK21) \
	-I kusi/version-code.init.gradle -PkusiVersionCode=$(VERSION_CODE) \
	-Pandroid.injected.signing.store.file='$(call prop,storeFile)' \
	-Pandroid.injected.signing.store.password='$(call prop,storePassword)' \
	-Pandroid.injected.signing.key.alias='$(call prop,keyAlias)' \
	-Pandroid.injected.signing.key.password='$(call prop,keyPassword)'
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
		-Pandroid.injected.signing.store.file='$(call prop,storeFile)' \
		-Pandroid.injected.signing.store.password='$(call prop,storePassword)' \
		-Pandroid.injected.signing.key.alias='$(call prop,keyAlias)' \
		-Pandroid.injected.signing.key.password='$(call prop,keyPassword)'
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

define guarded_install
	@test -n "$(DEVICE)" || { echo "Give DEVICE=<adb serial>"; exit 1; }
	@if [ "$(DEVICE)" = "$(LOOP_SERIAL)" ] && [ "$(LOOP_PHONE)" != "yes" ]; then \
		echo "$(DEVICE) is the loop phone. Refused without LOOP_PHONE=yes (owner go-ahead)."; exit 1; fi
	@$(MAKE) --no-print-directory verify
	@echo "installed on $(DEVICE): $$($(ADB) -s $(DEVICE) shell dumpsys package $(PKG) | grep -m2 -E 'versionCode|versionName' | tr -s ' ' | tr '\n' ' ')"
	$(ADB) -s $(DEVICE) install -r $(1)
endef

install-phone:
	$(call guarded_install,$(DIST)/app-full-release.apk)

install-watch:
	$(call guarded_install,$(DIST)/wear-full-release.apk)

# Unit tests of the dosing module only. Never run the whole test suite on this Mac.
test-aps:
	./gradlew :plugins:aps:testAndroidHostTest -Porg.gradle.java.installations.paths=$(JDK21)

clean:
	rm -rf $(DIST)

upstream-status:
	@echo "AutoISF port (blaqone):"
	@git ls-remote --heads https://github.com/blaqone/AAPS-autoISF.git aaps4-autoisf aaps4-autoisf-dev | cut -c1-10,41-
	@echo "pinned: $$(git rev-parse --short mirror/blaqone-aaps4-autoisf 2>/dev/null)"
	@echo "nightscout AAPS 4 tags:"
	@git ls-remote --tags https://github.com/nightscout/AndroidAPS.git | awk '{print $$2}' | sed 's|refs/tags/||' | grep -E '^4\.' | grep -v '\^{}' | sort -V | tail -5
	@echo "AutoISF fork (T-o-b-i-a-s) branches on 4.x:"
	@git ls-remote --heads https://github.com/T-o-b-i-a-s/AndroidAPS.git | awk '{print $$2}' | sed 's|refs/heads/||' | grep -E '^4\.' || echo "  none"
