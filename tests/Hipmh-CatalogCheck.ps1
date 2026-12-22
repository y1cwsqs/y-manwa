param([string]$FixtureDirectory)

$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot
$cache = if ($env:GRADLE_USER_HOME) { Join-Path $env:GRADLE_USER_HOME 'caches/modules-2/files-2.1' } else { Join-Path $HOME '.gradle/caches/modules-2/files-2.1' }
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java' }
$source = Join-Path $repo 'shared/src/commonMain/kotlin/com/liar/jmcomicplus/data/network/hipmh'

function CachedJar($group, $artifact, $version) {
    $location = Join-Path $cache "$group/$artifact/$version"
    $jar = Get-ChildItem -LiteralPath $location -Recurse -Filter "$artifact-$version.jar" -File | Select-Object -First 1
    if (!$jar) { throw "Missing cached dependency $group`:$artifact`:$version" }
    $jar.FullName
}

$stdlib = CachedJar 'org.jetbrains.kotlin' 'kotlin-stdlib' '2.4.10'
$annotations = CachedJar 'org.jetbrains' 'annotations' '23.0.0'
$compiler = @(
    CachedJar 'org.jetbrains.kotlin' 'kotlin-compiler-embeddable' '2.4.10'
    CachedJar 'org.jetbrains.kotlin' 'kotlin-build-tools-api' '2.4.10'
    CachedJar 'org.jetbrains.kotlin' 'kotlin-reflect' '1.6.10'
    CachedJar 'org.jetbrains.kotlinx' 'kotlinx-coroutines-core-jvm' '1.8.0'
    $stdlib
    $annotations
)
$libraries = @(
    $stdlib
    $annotations
    CachedJar 'org.jetbrains.kotlinx' 'kotlinx-coroutines-core-jvm' '1.11.0'
    CachedJar 'org.jetbrains.kotlinx' 'kotlinx-serialization-json-jvm' '1.11.0'
    CachedJar 'org.jetbrains.kotlinx' 'kotlinx-serialization-core-jvm' '1.11.0'
    CachedJar 'org.jetbrains.kotlinx' 'kotlinx-io-core-jvm' '0.9.1'
    CachedJar 'org.jetbrains.kotlinx' 'kotlinx-io-bytestring-jvm' '0.9.1'
    CachedJar 'io.ktor' 'ktor-http-jvm' '3.5.2'
    CachedJar 'io.ktor' 'ktor-utils-jvm' '3.5.2'
    CachedJar 'io.ktor' 'ktor-io-jvm' '3.5.2'
)
$build = Join-Path ([IO.Path]::GetTempPath()) "hipmh-catalog-check-$([Guid]::NewGuid())"
New-Item -Path $build -ItemType Directory | Out-Null
try {
    $output = Join-Path $build 'catalog-check.jar'
    $sep = [IO.Path]::PathSeparator
    $inputs = @('HipmhUrls.kt', 'HipmhCatalog.kt', 'HipmhHtml.kt') | ForEach-Object { Join-Path $source $_ }
    & $java -cp ($compiler -join $sep) org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath ($libraries -join $sep) -d $output @inputs (Join-Path $PSScriptRoot 'HipmhCatalogCheck.kt')
    if ($LASTEXITCODE -ne 0) { throw "Compilation failed: $LASTEXITCODE" }
    [string[]]$testArgs = if ($FixtureDirectory) { @($FixtureDirectory) } else { @() }
    & $java -cp ((@($output) + $libraries) -join $sep) com.liar.jmcomicplus.data.network.hipmh.HipmhCatalogCheckKt @testArgs
    if ($LASTEXITCODE -ne 0) { throw "Hipmh catalog check failed: $LASTEXITCODE" }
} finally {
    $resolved = (Resolve-Path -LiteralPath $build).Path
    if ($resolved -eq $build -and (Split-Path -Leaf $resolved) -match '^hipmh-catalog-check-[0-9a-f-]{36}$') {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
