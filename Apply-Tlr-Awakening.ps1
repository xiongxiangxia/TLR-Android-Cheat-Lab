param(
    [Parameter(Mandatory)][string]$OriginalObb,
    [Parameter(Mandatory)][string]$Delta,
    [string]$OutputDirectory = 'patched-patch2'
)

$ErrorActionPreference = 'Stop'
$source = Get-Item -LiteralPath $OriginalObb
$deltaFile = Get-Item -LiteralPath $Delta
[byte[]]$compressed = [IO.File]::ReadAllBytes($deltaFile.FullName)
if ($compressed.Length -lt 7) { throw 'Invalid delta file.' }
$payload = [IO.MemoryStream]::new($compressed, 2, $compressed.Length - 6)
$inflater = [IO.Compression.DeflateStream]::new($payload, [IO.Compression.CompressionMode]::Decompress)
$reader = [IO.StreamReader]::new($inflater)
try { $patch = $reader.ReadToEnd() | ConvertFrom-Json } finally { $reader.Dispose() }

if ($source.Length -ne $patch.size -or (Get-FileHash -Algorithm SHA1 -LiteralPath $source.FullName).Hash -ine $patch.original_sha1) {
    throw 'The OBB is not the original patch2 file for the supported game version.'
}
$directory = New-Item -ItemType Directory -Force -Path $OutputDirectory
$destination = Join-Path $directory.FullName $source.Name
if ((Test-Path -LiteralPath $destination) -or (Test-Path -LiteralPath "$destination.hash") -or (Test-Path -LiteralPath "$destination.check")) {
    throw 'An output file already exists. Choose an empty output directory.'
}
[IO.File]::Copy($source.FullName, $destination, $false)
$stream = [IO.File]::Open($destination, [IO.FileMode]::Open, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
try {
    [long]$previousEnd = 0
    foreach ($operation in $patch.operations) {
        [long]$offset = $operation[0]
        [string]$hex = $operation[1]
        if ($hex.Length % 2 -ne 0) { throw 'Invalid delta bytes.' }
        [byte[]]$bytes = New-Object byte[] ($hex.Length / 2)
        for ($i = 0; $i -lt $bytes.Length; $i++) {
            $bytes[$i] = [Convert]::ToByte($hex.Substring($i * 2, 2), 16)
        }
        if ($offset -lt $previousEnd -or $offset + $bytes.Length -gt $patch.size) { throw 'Invalid delta offset.' }
        $stream.Position = $offset
        $stream.Write($bytes, 0, $bytes.Length)
        $previousEnd = $offset + $bytes.Length
    }
} finally { $stream.Dispose() }

if ((Get-FileHash -Algorithm SHA1 -LiteralPath $destination).Hash -ine $patch.modified_sha1) {
    throw 'Patched OBB SHA-1 verification failed.'
}
[IO.File]::WriteAllText("$destination.hash", $patch.modified_sha1, [Text.Encoding]::ASCII)
New-Item -ItemType File -Path "$destination.check" | Out-Null
Write-Output "Verified patched OBB: $destination"
