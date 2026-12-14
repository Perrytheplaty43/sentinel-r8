#!/bin/sh
DIRNAME=$(dirname "$0")
WRAPPER_JAR="$DIRNAME/gradle/wrapper/gradle-wrapper.jar"
if [ -f "$WRAPPER_JAR" ]; then
    exec java -Dorg.gradle.appname=gradlew -classpath "$WRAPPER_JAR" org.gradle.wrapper.GradleWrapperMain "$@"
fi
CACHED_GRADLE="$HOME/.gradle/wrapper/dists/gradle-8.10.2-bin/a04bxjujx95o3nb99gddekhwo/gradle-8.10.2/bin/gradle"
if [ -x "$CACHED_GRADLE" ]; then
    exec "$CACHED_GRADLE" "$@"
fi
echo "ERROR: Neither gradle-wrapper.jar nor cached Gradle 8.10.2 was found." >&2
exit 1
