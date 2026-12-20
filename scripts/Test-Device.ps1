param(
 [Parameter(Mandatory)][string]$Serial,
 [string]$Model,
 [string]$TestClass
)
$ErrorActionPreference='Stop'
function Invoke-TargetAdb {
 $output = & adb -s $Serial @args
 if ($LASTEXITCODE -ne 0) { throw "ADB failed on $Serial. $output" }
 $output
}
$actual = (Invoke-TargetAdb shell getprop ro.product.model).Trim()
if ($Model -and $actual -ne $Model) { throw "Expected $Model but found $actual" }
$root = Join-Path $PSScriptRoot '../app/build/outputs/apk'
foreach ($item in @(
 @{ path='debug'; id='dev.noctra.sandbox' },
 @{ path='androidTest/debug'; id='dev.noctra.sandbox.test' }
)){
 $folder=Join-Path $root $item.path
 $metadata=Get-Content (Join-Path $folder 'output-metadata.json') -Raw | ConvertFrom-Json
 if ($metadata.applicationId -ne $item.id) { throw "Refusing non-sandbox package" }
 $file=Join-Path $folder $metadata.elements[0].outputFile
 $install=Invoke-TargetAdb install -r -t $file
 if (($install -join ' ') -notmatch 'Success') {throw "$install"}
}
$filterArgs=@()
if ($TestClass) {
 if ($TestClass -notmatch '^[a-zA-Z0-9._#]+$') {throw 'Invalid test name'}
 $filterArgs=@('-e','class',$TestClass)
}
$results=Invoke-TargetAdb shell am instrument -w @filterArgs dev.noctra.sandbox.test/androidx.test.runner.AndroidJUnitRunner
$results
if (($results -join "`n") -notmatch 'OK \([1-9][0-9]* tests?\)') {throw 'Instrumentation failed'}
