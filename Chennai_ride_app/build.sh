#!/bin/sh
# Compiles with javac --release 17, runs the simulated day and the self-check, and saves both outputs in output.txt.
set -e
cd "$(dirname "$0")"
rm -rf out
javac --release 17 -encoding UTF-8 -d out $(find src -name '*.java')
java -cp out com.ridehailing.app.ChennaiRideApp > output.txt
echo >> output.txt
status=0
java -cp out com.ridehailing.check.SelfCheck >> output.txt || status=$?
cat output.txt
exit $status
