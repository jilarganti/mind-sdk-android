#!/bin/bash

set -e

if [ "$(lsb_release -sci)" != $'Debian\nbullseye' ]; then
    echo "WebRTC library can be built on Debian Bullseye only" 1>&2
    exit 1
fi

WEBRTC_DIRECTORY="$PWD/$(dirname "$0")"

mkdir -p build/webrtc_android
git clone https://chromium.googlesource.com/chromium/tools/depot_tools.git build/depot_tools
export PATH="$PWD/build/depot_tools:$PATH"
cd build/webrtc_android
fetch --nohooks webrtc_android
cd src
git checkout branch-heads/5060 # Which corresponds to Chromium 103 <https://chromiumdash.appspot.com/branches>
gclient sync -D
./build/install-build-deps-android.sh
# Disable `telephone-event/*` audio payloads.
sed -Ei 's/dtmf->second = true/dtmf->second = false/' media/engine/webrtc_voice_engine.cc
# Disable all audio codecs except Opus.
sed -Ei 's/<AudioEncoderMultiChannelOpus>,/<AudioEncoderMultiChannelOpus>>();/; /AudioEncoderIsac|AudioEncoderG722|AudioEncoderIlbc|AudioEncoderG711/d' api/audio_codecs/builtin_audio_encoder_factory.cc
sed -Ei 's/<AudioDecoderMultiChannelOpus>,/<AudioDecoderMultiChannelOpus>>();/; /AudioDecoderIsac|AudioDecoderG722|AudioDecoderIlbc|AudioDecoderG711/d' api/audio_codecs/builtin_audio_decoder_factory.cc
# Make `PeerConnectionFactory` class load native WebRTC library from `libwebrtc.so` file.
sed -Ei 's/jingle_peerconnection_so/webrtc/' sdk/android/api/org/webrtc/PeerConnectionFactory.java
./tools_webrtc/android/build_aar.py
unzip libwebrtc.aar
cp classes.jar "$WEBRTC_DIRECTORY/libwebrtc.jar"
cp jni/armeabi-v7a/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/armeabi-v7a/libwebrtc.so"
cp jni/arm64-v8a/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/arm64-v8a/libwebrtc.so"
cp jni/x86/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/x86/libwebrtc.so"
cp jni/x86_64/libjingle_peerconnection_so.so "$WEBRTC_DIRECTORY/jni/x86_64/libwebrtc.so"
rm -rf "$WEBRTC_DIRECTORY/build"
