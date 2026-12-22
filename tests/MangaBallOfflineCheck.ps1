param(
    [string]$LiveProxy,
    [switch]$WithSql,
    [string]$SqliteJdbc
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$generated = Join-Path $repo 'shared/build/generated/sqldelight/code/AppDatabase/commonMain'
function Require-Jar($group, $artifact, $version) {
    $jar = Get-ChildItem -LiteralPath "$cache\$group\$artifact\$version" -Recurse -File -Filter "$artifact-$version.jar" | Select-Object -First 1
    if (!$jar) { throw "Missing cached dependency: $group/$artifact/$version" }
    $jar.FullName
}

$stdlib = Require-Jar 'org.jetbrains.kotlin' 'kotlin-stdlib' '2.4.10'
$coroutines = Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-coroutines-core-jvm' '1.11.0'
$annotations = (Get-ChildItem -LiteralPath "$cache\org.jetbrains\annotations" -Recurse -File -Filter 'annotations-*.jar' | Select-Object -First 1).FullName
$compiler = @((Require-Jar 'org.jetbrains.kotlin' 'kotlin-compiler-embeddable' '2.4.10'), $stdlib, $annotations, $coroutines,
    (Require-Jar 'org.jetbrains.kotlin' 'kotlin-script-runtime' '2.4.10'), (Require-Jar 'org.jetbrains.kotlin' 'kotlin-reflect' '2.2.21'))
$deps = @($stdlib, $coroutines, $annotations, (Require-Jar 'org.slf4j' 'slf4j-api' '2.0.18'),
    (Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-serialization-core-jvm' '1.11.0'),
    (Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-serialization-json-jvm' '1.11.0')) +
    @(Get-ChildItem -LiteralPath "$cache\io.ktor" -Recurse -File -Filter '*-jvm-3.5.2.jar' | ForEach-Object FullName) +
    @(Get-ChildItem -LiteralPath "$cache\org.jetbrains.kotlinx" -Recurse -File -Filter 'kotlinx-io-*-jvm-*.jar' | ForEach-Object FullName)
$src = Join-Path $repo 'shared/src/commonMain/kotlin/com/liar/jmcomicplus/data/network/mangaball'
$files = @((Join-Path $src 'MangaBallUrls.kt'), (Join-Path $src 'MangaBallPayloads.kt'),
    (Join-Path $src 'MangaBallHttp.kt'), (Join-Path $PSScriptRoot 'MangaBallPublicApiCheck.kt'))
if ($WithSql) {
    if (!$SqliteJdbc -or !(Test-Path -LiteralPath $SqliteJdbc -PathType Leaf)) { throw 'Pass -SqliteJdbc with the path to a local sqlite-jdbc jar.' }
    if (!(Get-ChildItem -LiteralPath $generated -Recurse -File -Filter MangaBallRefsQueries.kt)) { throw 'Generate the app SQLDelight sources before running -WithSql.' }
    $deps += @($SqliteJdbc, (Require-Jar 'app.cash.sqldelight' 'sqlite-driver' '2.3.2'),
        (Require-Jar 'app.cash.sqldelight' 'jdbc-driver' '2.3.2'), (Require-Jar 'app.cash.sqldelight' 'runtime-jvm' '2.3.2'))
    $files += @((Join-Path $src 'MangaBallRefIndex.kt'), (Join-Path $PSScriptRoot 'MangaBallRefIndexCheck.kt')) +
        @(Get-ChildItem -LiteralPath $generated -Recurse -File -Filter '*.kt' | ForEach-Object FullName)
}
$out = Join-Path ([System.IO.Path]::GetTempPath()) ('mangaball-check-' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $out | Out-Null
java -cp ($compiler -join ';') org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp ($deps -join ';') -d $out @files
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$classPath = (@($out) + $deps) -join ';'
$smoke = @()
if ($LiveProxy) { $smoke = @($LiveProxy) }
java -cp $classPath com.liar.jmcomicplus.data.network.mangaball.MangaBallPublicApiCheckKt @smoke
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
if ($WithSql) { java -cp $classPath com.liar.jmcomicplus.data.network.mangaball.MangaBallRefIndexCheckKt }
exit $LASTEXITCODE
