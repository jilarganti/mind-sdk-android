#!/bin/bash

set -e

if [ "$(lsb_release -sci)" != $'Debian\nbuster' ]; then
    echo "WebRTC library can be built on Debian Buster only" 1>&2
    exit 1
fi

WEBRTC_DIRECTORY="$PWD/$(dirname "$0")"

mkdir -p build/webrtc_android
git clone https://chromium.googlesource.com/chromium/tools/depot_tools.git build/depot_tools
export PATH="$PWD/build/depot_tools:$PATH"
cd build/webrtc_android
fetch --nohooks webrtc_android
cd src
git checkout branch-heads/4515 # Which corresponds to Chromium 92 <https://chromiumdash.appspot.com/branches>
gclient sync -D
./build/install-build-deps-android.sh
sed -i 's|jingle_peerconnection_so|webrtc|' sdk/android/api/org/webrtc/PeerConnectionFactory.java
./tools_webrtc/android/build_aar.py
unzip libwebrtc.aar
cp classes.jar "$WEBRTC_DIRECTORY/libwebrtc.jar"
cp jni/armeabi-v7a/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/armeabi-v7a/libwebrtc.so"
cp jni/arm64-v8a/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/arm64-v8a/libwebrtc.so"
cp jni/x86/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/x86/libwebrtc.so"
cp jni/x86_64/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/x86_64/libwebrtc.so"
rm -rf "$WEBRTC_DIRECTORY/build"
