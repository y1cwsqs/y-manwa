param(
    [Parameter(Mandatory = $true)]
    [string] $CorePath,
    [string] $GradleCache = $(if ($env:GRADLE_USER_HOME) {
        Join-Path $env:GRADLE_USER_HOME 'caches/modules-2/files-2.1'
    } else {
        Join-Path $HOME '.gradle/caches/modules-2/files-2.1'
    })
)

$ErrorActionPreference = 'Stop'
$core = Get-Item -LiteralPath $CorePath
if ($core.PSIsContainer) { throw 'Pass the official Mihomo v1.19.35 Windows executable as -CorePath.' }
$java = (Get-Command java -CommandType Application).Source
$separator = [IO.Path]::PathSeparator
$kotlin = '2.4.10'

function Get-CachedJar($group, $artifact, $version) {
    $location = Join-Path $GradleCache "$group/$artifact/$version"
    $jar = Get-ChildItem -LiteralPath $location -Recurse -File -Filter "$artifact-$version.jar" -ErrorAction SilentlyContinue |
        Select-Object -First 1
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
) -join $separator
$classpath = @(
    Get-CachedJar org.jetbrains.kotlinx kotlinx-serialization-json-jvm 1.11.0
    Get-CachedJar org.jetbrains.kotlinx kotlinx-serialization-core-jvm 1.11.0
    $stdlib
    $annotations
) -join $separator

$proxy = Join-Path $PSScriptRoot '../shared/src/androidMain/kotlin/com/liar/jmcomicplus/proxy'
$build = Join-Path ([IO.Path]::GetTempPath()) "proxy-core-config-check-$([guid]::NewGuid())"
New-Item -Path $build -ItemType Directory | Out-Null
try {
    $output = Join-Path $build 'proxy-core-config-check.jar'
    & $java -cp $compiler org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect `
        -classpath $classpath -d $output (Join-Path $proxy 'ProxyRateFilter.kt') (Join-Path $PSScriptRoot 'ProxyCoreConfigCheck.kt')
    if ($LASTEXITCODE -ne 0) { throw "Kotlin compilation failed (exit $LASTEXITCODE)" }
    & $java -cp "$output$separator$classpath" com.liar.jmcomicplus.proxy.ProxyCoreConfigCheckKt $core.FullName $build
    if ($LASTEXITCODE -ne 0) { throw "Proxy core configuration check failed (exit $LASTEXITCODE)" }
} finally {
    $resolved = (Resolve-Path -LiteralPath $build).Path
    if ($resolved -eq $build -and (Split-Path -Leaf $resolved) -match '^proxy-core-config-check-[0-9a-f-]{36}$') {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
