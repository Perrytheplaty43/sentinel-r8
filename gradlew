#!/bin/sh
# Gradle start-up script. Uses gradle/wrapper/gradle-wrapper.jar (downloads Gradle 8.10.2 on first
# use); falls back to an already cached Gradle 8.10.2 if the jar is missing.
# The Android Gradle plugin needs JDK 17+: JAVA_HOME wins, then Android Studio's bundled JBR,
# then whatever `java` is on PATH.
DIRNAME=$(dirname "$0")

if [ -z "$JAVA_HOME" ]; then
    for candidate in \
        "/c/Program Files/Android/Android Studio/jbr" \
        "/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
        "/opt/android-studio/jbr" \
        "$HOME/android-studio/jbr"; do
        if [ -x "$candidate/bin/java" ] || [ -x "$candidate/bin/java.exe" ]; then
            JAVA_HOME="$candidate"
            export JAVA_HOME
            break
        fi
    done
fi
if [ -n "$JAVA_HOME" ]; then
    JAVACMD="$JAVA_HOME/bin/java"
else
    JAVACMD=java
fi

WRAPPER_JAR="$DIRNAME/gradle/wrapper/gradle-wrapper.jar"
if [ -f "$WRAPPER_JAR" ]; then
    exec "$JAVACMD" $DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS -Dorg.gradle.appname=gradlew -classpath "$WRAPPER_JAR" org.gradle.wrapper.GradleWrapperMain "$@"
fi
CACHED_GRADLE="$HOME/.gradle/wrapper/dists/gradle-8.10.2-bin/a04bxjujx95o3nb99gddekhwo/gradle-8.10.2/bin/gradle"
if [ -x "$CACHED_GRADLE" ]; then
    exec "$CACHED_GRADLE" "$@"
fi
echo "ERROR: Neither gradle-wrapper.jar nor cached Gradle 8.10.2 was found." >&2
exit 1
