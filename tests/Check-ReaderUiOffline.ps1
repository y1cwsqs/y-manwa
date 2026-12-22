param([string]$MainClasses)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
if (!$MainClasses) { $MainClasses = Join-Path $repo 'shared/build/classes/kotlin/android/main' }
$MainClasses = (Resolve-Path -LiteralPath $MainClasses).Path
$cache = Join-Path $env:USERPROFILE '.gradle/caches/modules-2/files-2.1'
function Require-Jar($group, $artifact, $version) {
    $jar = Get-ChildItem -LiteralPath "$cache/$group/$artifact/$version" -Recurse -File -Filter "$artifact-$version.jar" | Select-Object -First 1
    if (!$jar) { throw "Missing cached dependency: $group/$artifact/$version" }
    $jar.FullName
}

$stdlib = Require-Jar 'org.jetbrains.kotlin' 'kotlin-stdlib' '2.4.10'
$coroutines = Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-coroutines-core-jvm' '1.11.0'
$annotations = Require-Jar 'org.jetbrains' 'annotations' '23.0.0'
$compiler = @((Require-Jar 'org.jetbrains.kotlin' 'kotlin-compiler-embeddable' '2.4.10'), $stdlib, $coroutines, $annotations,
    (Require-Jar 'org.jetbrains.kotlin' 'kotlin-script-runtime' '2.4.10'), (Require-Jar 'org.jetbrains.kotlin' 'kotlin-reflect' '2.2.21'))
$plugin = Require-Jar 'org.jetbrains.kotlin' 'kotlin-compose-compiler-plugin-embeddable' '2.4.10'
$groups = '^((org\.jetbrains\.|androidx\.)?compose\..+|org\.jetbrains\.androidx\.navigation|androidx\.(lifecycle|collection|annotation|savedstate)|io\.ktor|no\.synth|org\.jetbrains\.skiko)$'
$desktop = Get-ChildItem -LiteralPath $cache -Directory | Where-Object Name -Match $groups | ForEach-Object {
    Get-ChildItem -LiteralPath $_.FullName -Recurse -File -Filter '*.jar'
} | Where-Object Name -Match '(-desktop|-jvm|-awt)-(1\.12\.0(-alpha03)?|1\.7\.3|2\.11\.0|2\.9\.2|1\.4\.0|1\.5\.0|1\.10\.0|3\.5\.2|0\.15\.0|0\.150\.1)\.jar$' | Select-Object -ExpandProperty FullName
$deps = @($MainClasses, $stdlib, $coroutines, $annotations,
    (Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-coroutines-swing' '1.11.0'),
    (Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-serialization-core-jvm' '1.11.0'),
    (Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-serialization-json-jvm' '1.11.0'),
    (Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-io-core-jvm' '0.9.1'),
    (Require-Jar 'org.jetbrains.kotlinx' 'kotlinx-io-bytestring-jvm' '0.9.1'),
    (Require-Jar 'com.squareup.okio' 'okio-jvm' '3.18.1')) + $desktop

Push-Location $repo
try {
    $out = 'build/reader-ui-offline-check/classes'
    New-Item -ItemType Directory -Path $out -Force | Out-Null
    $ui = 'shared/src/commonMain/kotlin/com/liar/jmcomicplus/ui'
    $source = @("$ui/reader/ReaderViewModel.kt", "$ui/reader/ReaderScreen.kt", "$ui/navigation/Routes.kt",
        "$ui/manwa/ManwaViewModel.kt", 'tests/ReaderUiOfflineCheck.kt')
    java -Xmx1800m -cp ($compiler -join ';') org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 11 `
        "-Xfriend-paths=$MainClasses" "-Xplugin=$plugin" -cp ($deps -join ';') -d $out @source
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    java '-Djava.awt.headless=true' -cp ((@($out) + $deps) -join ';') com.liar.jmcomicplus.ui.reader.ReaderUiOfflineCheckKt
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
