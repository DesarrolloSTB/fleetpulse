#!/usr/bin/env bash
set -u
url=${1:-https://grupo1qa.programacionwebuce.net/actuator/health}
duration=${2:-300}
requests=0 failures=0 longest=0 previous='' start=-1
declare -a readers

probe() {
  local status stamp
  stamp=$(date -Is)
  status=$(curl --silent --output /dev/null --max-time 2 --write-out '%{http_code}' -- "$url") || status=000
  echo "$stamp $status"
}

# Read in launch order even when a slow request finishes after the next one.
for ((tick=0; tick<duration+2; tick++)); do
  if ((tick < duration)); then
    ((requests++))
    exec {reader}< <(probe)
    readers[tick]=$reader
  fi
  if ((tick >= 2)); then
    sample=$((tick-2))
    reader=${readers[sample]}
    read -r stamp status <&"$reader" || status=000
    exec {reader}<&-
    if [[ $status != "$previous" ]]; then
      printf '%s  %s\n' "$stamp" "$status"
      previous=$status
    fi
    if [[ $status == 200 ]]; then
      start=-1
    else
      ((failures++))
      ((start < 0)) && start=$sample
      length=$((sample-start+1))
      ((length > longest)) && longest=$length
    fi
  fi
  ((tick+1 < duration)) && sleep 1
done
printf 'Requests: %d  Failures: %d  Longest failure: %d s\n' "$requests" "$failures" "$longest"
