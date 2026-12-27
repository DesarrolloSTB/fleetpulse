#!/usr/bin/env bash
# Writes the values of Firebase in the Android project that Tauri made, so an SOS rings with the app closed (FTW-120).
# GOOGLE_SERVICES_JSON is the text of google-services.json. Without it the app works as before.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -z "${GOOGLE_SERVICES_JSON:-}" ]; then
  echo "GOOGLE_SERVICES_JSON is not set: an SOS will not ring with the app closed."
  exit 0
fi
jq -re --arg app "$(jq -r .identifier tauri.conf.json)" '
  first(.client[] | select(.client_info.android_client_info.package_name == $app)) as $client
  | {google_app_id: $client.client_info.mobilesdk_app_id, google_api_key: $client.api_key[0].current_key,
     gcm_defaultSenderId: .project_info.project_number, project_id: .project_info.project_id}
  | "<resources>", (to_entries[] | "    <string name=\"\(.key)\" translatable=\"false\">\(.value)</string>"), "</resources>"
' <<< "$GOOGLE_SERVICES_JSON" > gen/android/app/src/main/res/values/firebase.xml
