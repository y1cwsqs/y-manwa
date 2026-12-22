param(
    [string] $GradleCache = $(if ($env:GRADLE_USER_HOME) {
        Join-Path $env:GRADLE_USER_HOME 'caches/modules-2/files-2.1'
    } else {
        Join-Path $HOME '.gradle/caches/modules-2/files-2.1'
    })
)

$ErrorActionPreference = 'Stop'
$java = (Get-Command java -CommandType Application).Source
$separator = [IO.Path]::PathSeparator
$kotlin = '2.4.10'

function Get-CachedJar($group, $artifact, $version) {
    $location = Join-Path $GradleCache "$group/$artifact/$version"
    $jar = Get-ChildItem -LiteralPath $location -Recurse -File -Filter "$artifact-$version.jar" | Select-Object -First 1
    if (!$jar) { throw "Missing offline dependency: $group`:$artifact`:$version" }
    $jar.FullName
}

$stdlib = Get-CachedJar org.jetbrains.kotlin kotlin-stdlib $kotlin
$annotations = Get-CachedJar org.jetbrains annotations 23.0.0
$compiler = @(
    Get-CachedJar org.jetbrains.kotlin kotlin-compiler-embeddable $kotlin
    Get-CachedJar org.jetbrains.kotlin kotlin-build-tools-api $kotlin
    Get-CachedJar org.jetbrains.kotlin kotlin-script-runtime $kotlin
    Get-CachedJar org.jetbrains.kotlin kotlin-daemon-embeddable $kotlin
    Get-CachedJar org.jetbrains.kotlin kotlin-reflect 1.6.10
    Get-CachedJar org.jetbrains.kotlinx kotlinx-coroutines-core-jvm 1.8.0
    $stdlib
    $annotations
)
$classpath = @(
    Get-CachedJar org.jetbrains.kotlinx kotlinx-serialization-json-jvm 1.11.0
    Get-CachedJar org.jetbrains.kotlinx kotlinx-serialization-core-jvm 1.11.0
    $stdlib
    $annotations
) -join $separator

$update = Join-Path $PSScriptRoot '../shared/src/commonMain/kotlin/com/liar/jmcomicplus/data/update'
$sources = @('GitHubReleaseParser.kt','UpdateConstants.kt','UpdateState.kt','ReleaseInfo.kt','SemVersion.kt') |
    ForEach-Object { Join-Path $update $_ }
$output = Join-Path ([IO.Path]::GetTempPath()) "github-updater-check-$([guid]::NewGuid()).jar"
try {
    & $java -cp ($compiler -join $separator) org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect `
        -classpath $classpath -d $output @sources (Join-Path $PSScriptRoot 'GitHubUpdaterCheck.kt')
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed (exit $LASTEXITCODE)" }
    & $java -cp "$output$separator$classpath" com.liar.jmcomicplus.data.update.GitHubUpdaterCheckKt
    if ($LASTEXITCODE -ne 0) { throw "GitHub updater check failed (exit $LASTEXITCODE)" }
} finally {
    $generated = Get-Item -LiteralPath $output -ErrorAction SilentlyContinue
    if ($generated -and !$generated.PSIsContainer -and $generated.FullName -eq $output) {
        Remove-Item -LiteralPath $generated.FullName
    }
}
