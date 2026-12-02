#!/bin/sh
# Generates the Java classes for the ASN.1 modules in src/main/asn.1 with the jASN1 compiler of the
# same version as the jasn1 runtime in pom.xml.
#
#   scripts/generate-asn1.sh                  regenerate src/main/java-generated
#   scripts/generate-asn1.sh target/generated generate elsewhere (CI compares it with the committed code)
set -eu
cd "$(dirname "$0")/.."

out=${1:-src/main/java-generated}
version=$(sed -n '/<artifactId>jasn1<\/artifactId>/{n;s/.*<version>\(.*\)<\/version>.*/\1/p;}' pom.xml)
tools=target/jasn1-compiler

mkdir -p "$tools"
cat > "$tools/pom.xml" <<POM
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>local</groupId>
  <artifactId>jasn1-compiler-classpath</artifactId>
  <version>1</version>
  <dependencies>
    <dependency>
      <groupId>com.beanit</groupId>
      <artifactId>jasn1-compiler</artifactId>
      <version>$version</version>
    </dependency>
  </dependencies>
</project>
POM
mvn -B -ntp -q -f "$tools/pom.xml" dependency:copy-dependencies -DoutputDirectory=lib

rm -rf "$out.tmp"
mkdir -p "$out.tmp"
java -cp "$tools/lib/*" com.beanit.jasn1.compiler.Compiler -o "$out.tmp" -f src/main/asn.1/*.asn
if [ -f "$out/README" ]; then cp "$out/README" "$out.tmp/README"; else cp src/main/java-generated/README "$out.tmp/README"; fi
rm -rf "$out"
mv "$out.tmp" "$out"
