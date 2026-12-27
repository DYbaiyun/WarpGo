#!/bin/bash
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
export PATH=$JAVA_HOME/bin:/opt/android-sdk/platform-tools:$PATH
# Host is arm64: use the Termux-built aapt2; the Google Maven one is x86_64.
export AAPT2_OVERRIDE=/opt/termux-aapt/bin/aapt2
if [ -f "$(dirname "$0")/secrets.env" ]; then set -a; source "$(dirname "$0")/secrets.env"; set +a; fi
