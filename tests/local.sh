#!/bin/bash
set -euo pipefail
o=$(mktemp -d)
trap 'rm -rf "$o"' EXIT
javac -d "$o" NetworkClose.java FieldEvents.java AdbClient.java AdbQueue.java AdbIdentity.java AdbRoute.java Identity.java Link.java tests/{Hub,AdbTest,QueueTest,RouteTest,MoveTest,DuplexTest}.java
for t in Hub AdbTest QueueTest RouteTest MoveTest DuplexTest;do timeout 90 java -cp "$o" dev.lusecurity.hymini.$t;done
