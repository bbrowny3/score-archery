param(
    [switch]$StartRun,
    [int]$GradleExitCode = -1
)

$repoRoot = Split-Path -Parent $PSScriptRoot
$logDir = Join-Path $PSScriptRoot 'logs'
$markerPath = Join-Path $logDir 'latest-test-run.started'
$logPath = Join-Path $logDir 'latest-test-run.log'
$reportPath = Join-Path $PSScriptRoot 'テスト実行結果レポート.md'

if ($StartRun) {
    if (-not (Test-Path -LiteralPath $logDir)) {
        New-Item -ItemType Directory -Path $logDir -Force | Out-Null
    }
    [System.IO.File]::WriteAllText(
        $markerPath,
        [DateTime]::UtcNow.ToString('o'),
        [System.Text.Encoding]::ASCII
    )
    Write-Host 'Test run marker created.'
    exit 0
}

if (-not (Test-Path -LiteralPath $markerPath)) {
    Write-Error 'Test run marker is missing. Start the run through exec_test.bat.'
    exit 1
}

$runStartedAt = [DateTimeOffset]::Parse(
    [System.IO.File]::ReadAllText($markerPath).Trim(),
    [Globalization.CultureInfo]::InvariantCulture
).UtcDateTime
Remove-Item -LiteralPath $markerPath -Force

$unitResultsPath = Join-Path $repoRoot 'app\build\test-results\testDebugUnitTest'
$androidResultsPath = Join-Path $repoRoot 'app\build\outputs\androidTest-results\connected\debug'
$xmlFiles = @()
foreach ($resultPath in @($unitResultsPath, $androidResultsPath)) {
    if (Test-Path -LiteralPath $resultPath) {
        $xmlFiles += Get-ChildItem -LiteralPath $resultPath -File -Filter 'TEST-*.xml' |
            Where-Object { $_.LastWriteTimeUtc -ge $runStartedAt }
    }
}

$unitXmlFiles = @($xmlFiles | Where-Object { $_.FullName.StartsWith($unitResultsPath, [StringComparison]::OrdinalIgnoreCase) })
$androidXmlFiles = @($xmlFiles | Where-Object { $_.FullName.StartsWith($androidResultsPath, [StringComparison]::OrdinalIgnoreCase) })
$isComplete = $unitXmlFiles.Count -gt 0 -and $androidXmlFiles.Count -gt 0
$now = Get-Date -Format 'yyyy/MM/dd HH:mm:ss'

$total = 0
$passed = 0
$failed = 0
$skipped = 0
$testDetails = @()

$descMap = @{
    'TS-01' = '新規スコアカード作成・パラメータ選択'
    'TS-01-01' = '基本パラメータ選択の正常性確認'
    'TS-01-02' = '新規作成開始とScoringScreen遷移'
    'TS-01-03' = 'ラウンド数数値入力（1/10固定化バグ防止）'
    'TS-01-04' = '前回設定の自動復元'
    'TS-02' = 'スコアカード編集・履歴画面復帰'
    'TS-02-03' = '編集保存後の履歴画面への直接復帰'
    'TS-03' = 'デジタルスコアカード結果表示・集計'
    'TS-03-01' = 'サマリー集計 (Total, Hits, X, 10, 9, M)'
    'TS-03-04' = '左スワイプ（次へ）によるカード切り替え'
    'TS-03-05' = '履歴カード直接タップ時の対象セッション状態同期'
    'TS-04' = 'スコア修正・1本削除（アンドゥ）'
    'TS-04-01' = '1本削除によるスコア即時減算更新'
    'TS-05' = 'テンキー入力・的別ボタン制限'
    'TS-05-01' = 'RC 70m テンキー「10」入力（X誤判定防止）'
    'TS-06' = '全入力パターン網羅マトリクス検証'
    'TS-07' = 'グルーピング位置解析・仮想スコア計算'
    'TS-07-01' = '全ショット重ね合わせ・重心「＋」表示'
    'TS-07-03' = 'グルーピング補正ON時の仮想スコア算出'
    'TS-07-04' = '重心オフセット量・仮想スコアの数学的検証'
    'TS-07-05' = '的面描画リング境界とスコアリング閾値の一致'
    'TS-08' = '射順・エンド順カラーモード・ハイライト'
    'TS-09' = 'CSVデータエクスポート精度'
    'TS-09-02' = '19カラムCSVフォーマット・特殊文字エスケープ'
    'TS-10' = 'CSV・MyTargets ZIPインポート構造復元'
    'TS-10-01' = 'CSVインポートによるデータ復元'
    'TS-10-02' = 'ZIPパス無害化・破損ZIP安全処理'
    'TS-10-03' = 'エンド構造の動的復元'
    'TS-10-04' = 'エクスポート済みCSVファイルの自動判別'
    'TS-10-05' = '大量CSVデータのトランザクション一括バッチ'
    'TS-11' = '設定・カスタマイズ機能（テーマ・フォント・カラー）'
    'TS-11-01' = 'UI文字サイズ変更・SharedPreferences永続化'
    'TS-11-02' = '種別マークカラー変更・SharedPreferences永続化'
    'TS-12' = 'マルチラウンドタイトル設定・編集'
    'TS-13' = '的面キャンバス ジェスチャー操作'
    'TS-14' = 'テンキー入力ボタンの重複・一意性検証'
    'TS-14-01' = 'テンキーボタンが一意であり重複がないこと'
    'TS-15' = 'UIコンポーネントサイズ・レイアウト整合性'
    'TS-15-01' = 'Dimens.kt デザイン定数オブジェクトの実参照'
    'TS-16' = 'エラーハンドリング・通知イベント（UiEvent）'
    'TS-16-02' = 'replay = 0 による通知重複発火防止'
    'TS-16-03' = '座標データ不足時の解析ボタン無効化'
    'TS-16-04' = 'CSVインポート時ダイアログ文言の区別'
    'TS-17' = '拡大鏡（ルーペ）倍率設定・実描画連動'
    'TS-17-01' = '拡大鏡倍率スライダーの設定保持'
    'TS-17-03' = '設定された倍率での面ルーペ実描画と着弾記録'
    'TS-18' = '履歴画面の年月グルーピング・折りたたみ・降順ソート'
    'TS-18-02' = '最新月のみ展開・過去月デフォルト折りたたみ'
    'TS-18-03' = '数値ベースによる年月降順ソートの整合性'
}

foreach ($file in $xmlFiles) {
    $testType = if ($file.FullName.StartsWith($androidResultsPath, [StringComparison]::OrdinalIgnoreCase)) { 'インスツルメンテーション (UI)' } else { '単体テスト (JVM)' }
    [xml]$xml = Get-Content -Raw -LiteralPath $file.FullName

    foreach ($suite in $xml.SelectNodes('//testsuite')) {
        foreach ($case in $suite.SelectNodes('testcase')) {
            $total++
            $caseName = $case.name
            $class = $case.classname

            $testId = '仕様照合'
            if ($caseName -match '(?i)ts0*([0-9]+)[_-]0*([0-9]+)') {
                $num1 = [int]$Matches[1]
                $num2 = [int]$Matches[2]
                $testId = ('TS-' + $num1.ToString('D2') + '-' + $num2.ToString('D2'))
            } elseif ($caseName -match '(?i)ts0*([0-9]+)') {
                $num1 = [int]$Matches[1]
                $testId = ('TS-' + $num1.ToString('D2'))
            }

            $desc = if ($descMap.ContainsKey($testId)) { $descMap[$testId] } else { 'テスト仕様に基づく自動検証項目' }

            $failureNode = $case.SelectSingleNode('failure')
            $errorNode = $case.SelectSingleNode('error')
            $problemNode = if ($failureNode) { $failureNode } else { $errorNode }
            $failureDetail = if ($problemNode) {
                (($problemNode.GetAttribute('message') + "`n" + $problemNode.InnerText).Trim())
            } else {
                ''
            }

            if ($problemNode) {
                $failed++
                $status = '❌ NG'
            } elseif ($case.skipped) {
                $skipped++
                $status = 'SKIP'
            } else {
                $passed++
                $status = 'PASS'
            }

            $testDetails += [PSCustomObject]@{
                TestId = $testId
                Type = $testType
                Description = $desc
                Class = $class
                Name = $caseName
                Status = $status
                FailureDetail = $failureDetail
            }
        }
    }
}

# Sort testDetails logically by TestId
$testDetails = $testDetails | Sort-Object {
    if ($_.TestId -match 'TS-(\d+)-(\d+)') {
        $1 = [int]$Matches[1]; $2 = [int]$Matches[2]; "{0:D2}-{1:D2}" -f $1, $2
    } elseif ($_.TestId -match 'TS-(\d+)') {
        $1 = [int]$Matches[1]; "{0:D2}-00" -f $1
    } else {
        "ZZ-99"
    }
}, { $_.Class }, { $_.Name }

$passRate = if ($total -gt 0) { [math]::Round(($passed / $total) * 100, 1) } else { 0 }

$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine('# アーチェリー スコアアプリ (Score) テスト実行結果レポート（検証内容・仕様書対比版）')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('本書は `exec_test.bat` により自動実行された Gradle テスト結果 XML（JUnit 規格）を集計し、`test/テスト仕様書.md` のテストIDおよび検証内容（シナリオ概要）と対応付けて自動生成した公式結果レポートです。')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('---')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('## 📊 テスト実行概要')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('- **実施日時**: ' + $now)
[void]$sb.AppendLine('- **テスト環境**: Android エミュレータ (`emulator-5554`) ＆ JVM テストランナー')
[void]$sb.AppendLine('- **Gradle終了コード**: `' + $GradleExitCode + '`')
[void]$sb.AppendLine('- **今回の実行で更新されたJUnit XML**: JVM ' + $unitXmlFiles.Count + ' ファイル / Android ' + $androidXmlFiles.Count + ' ファイル')
[void]$sb.AppendLine('- **Gradle実行ログ**: `test/logs/latest-test-run.log`')
[void]$sb.AppendLine('- **総検証テストケース数**: **' + $total + ' ケース**')
[void]$sb.AppendLine('- **合格 (PASS)**: **' + $passed + ' ケース (' + $passRate + '%)**')
[void]$sb.AppendLine('- **不合格 (NG)**: **' + $failed + ' ケース**')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('---')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('## 📝 テスト実行結果明細（仕様書対応・検証内容付き）')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('| テストID | テスト種別 | 検証内容 (テスト仕様に基づく概要) | テストクラス / メソッド | 結果 |')
[void]$sb.AppendLine('| :---: | :---: | :--- | :--- | :---: |')

foreach ($item in $testDetails) {
    [void]$sb.AppendLine('| **' + $item.TestId + '** | ' + $item.Type + ' | ' + $item.Description + ' | `' + $item.Class + '.' + $item.Name + '` | **' + $item.Status + '** |')
}

[void]$sb.AppendLine('')
[void]$sb.AppendLine('## FAIL / ERROR 詳細')
[void]$sb.AppendLine('')
$failedItems = @($testDetails | Where-Object { $_.FailureDetail })
if ($failedItems.Count -eq 0) {
    [void]$sb.AppendLine('今回の実行でFAIL / ERRORになったテストはありません。')
} else {
    foreach ($item in $failedItems) {
        [void]$sb.AppendLine('### ' + $item.Class + '.' + $item.Name)
        [void]$sb.AppendLine('')
        [void]$sb.AppendLine('```text')
        [void]$sb.AppendLine($item.FailureDetail.Trim())
        [void]$sb.AppendLine('```')
        [void]$sb.AppendLine('')
    }
}

[void]$sb.AppendLine('')
[void]$sb.AppendLine('---')
[void]$sb.AppendLine('')
[void]$sb.AppendLine('## 総合判定')
[void]$sb.AppendLine('')

if (-not $isComplete -or $GradleExitCode -ne 0 -or $total -eq 0) {
    [void]$sb.AppendLine('* **総合評価**: **実行結果不完全 / Gradle失敗**')
    [void]$sb.AppendLine('* **特記事項**: JVMまたはAndroidの今回更新されたJUnit XMLが不足している、Gradleが失敗した、またはテスト結果がありません。上記の実行ログを確認してください。')
} elseif ($failed -eq 0) {
    [void]$sb.AppendLine('* **総合評価**: **完全合格 (ALL PASS)**')
    [void]$sb.AppendLine('* **特記事項**: 全 ' + $total + ' 件のテストケースにおいて失敗はなく、すべて正常に合格したことを自動記録・証明します。')
} else {
    [void]$sb.AppendLine('* **総合評価**: **一部不合格 (NG検出あり)**')
    [void]$sb.AppendLine('* **特記事項**: ' + $failed + ' 件のテストケースで失敗が検出されました。詳細ログをご確認ください。')
}

[System.IO.File]::WriteAllText($reportPath, $sb.ToString(), [System.Text.Encoding]::UTF8)
Write-Host "Report successfully generated at $reportPath" -ForegroundColor Green
if (-not $isComplete) {
    Write-Error 'JUnit XML results from both test tasks were not updated during this run.'
    exit 2
}
