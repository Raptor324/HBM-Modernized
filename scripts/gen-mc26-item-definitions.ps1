# Erzeugt die Item-Definitionen fuer Minecraft 26.x (assets/hbm_m/items/<id>.json) aus den 1.21.1-Item-Modellen.
#
# Ab 1.21.4 bestimmt pro Item eine Item-Definition, wie es gerendert wird; ohne sie ist jedes Item "missing".
# Quelle: Item-IDs aus der Sprachdatei (item.hbm_m.* / block.hbm_m.*), Modelle aus src/generated und src/main.
#   - parent builtin/entity     -> minecraft:special + hbm_m:legacy_bewlr (alter BEWLR, LegacyBewlrSpecialRenderer)
#   - overrides mit hbm_m:*     -> minecraft:range_dispatch ueber hbm_m:legacy (alte ItemProperties)
#   - sonst                     -> minecraft:model
#   Jedes Modell bekommt Tint-Quellen hbm_m:legacy_color 0..3 (alte Item-Farben; ohne Handler weiss).
#   minecraft:trim_type-Overrides entfallen (Ruestungs-Trims laufen in 26.x ueber Equipment).
#
# Ausgabe: src/mc26/resources (nur im 26.x-Build eingebunden, siehe build.neoforge.gradle.kts).
# Aufruf aus dem Projektordner:  powershell -ExecutionPolicy Bypass -File scripts/gen-mc26-item-definitions.ps1

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$modelDirs = @("$root/src/generated/resources/assets/hbm_m/models", "$root/src/main/resources/assets/hbm_m/models")
$langFile = "$root/src/generated/resources/assets/hbm_m/lang/en_us.json"
$outDir = "$root/src/mc26/resources/assets/hbm_m/items"

function Find-Model([string]$kind, [string]$name) {
    foreach ($dir in $modelDirs) {
        $path = "$dir/$kind/$name.json"
        if (Test-Path -LiteralPath $path) { return $path }
    }
    return $null
}

function Tints() {
    return @(0, 1, 2, 3 | ForEach-Object { [ordered]@{ type = 'hbm_m:legacy_color'; index = $_ } })
}

function Plain-Model([string]$model) {
    return [ordered]@{ type = 'minecraft:model'; model = $model; tints = (Tints) }
}

function Model-Ref([string]$ref) {
    if ($ref -notmatch ':') { $ref = "minecraft:$ref" }
    return $ref
}

$lang = Get-Content -Raw -LiteralPath $langFile | ConvertFrom-Json
$ids = [System.Collections.Generic.SortedSet[string]]::new()
$blockIds = [System.Collections.Generic.HashSet[string]]::new()
foreach ($key in $lang.PSObject.Properties.Name) {
    if ($key -match '^item\.hbm_m\.([a-z0-9_]+)$') { [void]$ids.Add($Matches[1]) }
    elseif ($key -match '^block\.hbm_m\.([a-z0-9_]+)$') { [void]$ids.Add($Matches[1]); [void]$blockIds.Add($Matches[1]) }
}

if (Test-Path -LiteralPath $outDir) { Remove-Item -Recurse -Force -LiteralPath $outDir }
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$stats = [ordered]@{ model = 0; special = 0; range = 0; block = 0; missing = 0 }
$missing = @()
$utf8 = New-Object System.Text.UTF8Encoding($false)

foreach ($id in $ids) {
    $itemModel = Find-Model 'item' $id
    $definition = $null
    if ($itemModel) {
        $json = Get-Content -Raw -LiteralPath $itemModel | ConvertFrom-Json
        $parent = [string]$json.parent
        if ($parent -eq 'minecraft:builtin/entity' -or $parent -eq 'builtin/entity') {
            $definition = [ordered]@{ type = 'minecraft:special'; base = "hbm_m:item/$id"; model = [ordered]@{ type = 'hbm_m:legacy_bewlr' } }
            $stats.special++
        } else {
            $fallback = Plain-Model "hbm_m:item/$id"
            $definition = $fallback
            if ($json.overrides) {
                # Pro hbm_m-Eigenschaft eine Stufe; Trims ignorieren. Mehrere Eigenschaften: die erste zaehlt.
                $byProp = [ordered]@{}
                foreach ($o in $json.overrides) {
                    $keys = @($o.predicate.PSObject.Properties | Where-Object { $_.Name -like 'hbm_m:*' })
                    if ($keys.Count -eq 0) { continue }
                    $prop = $keys[0].Name
                    if (-not $byProp.Contains($prop)) { $byProp[$prop] = @() }
                    $byProp[$prop] += [pscustomobject]@{ threshold = [double]$keys[0].Value; model = (Model-Ref $o.model) }
                }
                if ($byProp.Count -gt 0) {
                    $prop = @($byProp.Keys)[0]
                    $entries = @($byProp[$prop] | Sort-Object threshold | ForEach-Object {
                        [ordered]@{ threshold = $_.threshold; model = (Plain-Model $_.model) }
                    })
                    $definition = [ordered]@{
                        type = 'minecraft:range_dispatch'
                        property = 'hbm_m:legacy'
                        legacy_property = $prop
                        entries = $entries
                        fallback = $fallback
                    }
                    $stats.range++
                }
            }
            if ($definition.type -eq 'minecraft:model') { $stats.model++ }
        }
    } elseif ($blockIds.Contains($id) -and (Find-Model 'block' $id)) {
        $definition = Plain-Model "hbm_m:block/$id"
        $stats.block++
    } else {
        $missing += $id
        $stats.missing++
        continue
    }
    $text = ([ordered]@{ model = $definition } | ConvertTo-Json -Depth 20)
    [System.IO.File]::WriteAllText("$outDir/$id.json", $text + "`n", $utf8)
}

$stats.GetEnumerator() | ForEach-Object { "{0,-8} {1}" -f $_.Key, $_.Value }
if ($missing.Count -gt 0) {
    $missingFile = "$root/src/mc26/missing-item-definitions.txt"
    [System.IO.File]::WriteAllLines($missingFile, [string[]]$missing, $utf8)
    "Ohne Modell (siehe src/mc26/missing-item-definitions.txt): $($missing.Count)"
}
