#!/bin/sh
# Erzeugt die Referenzwerte für den Seed-Kreuztest direkt aus dem iOS-Code
# (Swift/Challengr/Challengr/Logic/ChallengeSeed.swift). Aufruf aus Android/Challengr:
#   tools/seed-tabelle.sh > app/src/test/resources/seed-ios.csv
set -e
ROOT=$(cd "$(dirname "$0")/../../.." && pwd)
TMP=$(mktemp -d)
cat > "$TMP/main.swift" <<'SWIFT'
let ids: [Int64] = Array(1...100) + [1_000, 65_535, 123_456_789, 9_876_543_210, Int64.max]
print("battleId;compass;country;reaction1;reaction2;reaction3;timing")
for id in ids {
    let country = Country.all.firstIndex(of: ChallengeSeed.country(battleId: id))!
    let r = ChallengeSeed.reactionDelays(battleId: id)
    print("\(id);\(ChallengeSeed.compassTarget(battleId: id));\(country);\(r[0]);\(r[1]);\(r[2]);\(ChallengeSeed.timingTarget(battleId: id))")
}
SWIFT
swiftc -O -o "$TMP/seed" "$ROOT/Swift/Challengr/Challengr/Logic/ChallengeSeed.swift" "$TMP/main.swift" >&2
"$TMP/seed"
rm -rf "$TMP"
