# 構成

## 全体の流れ

```text
MainActivity ── ui/WeatherApp ── ui/WeatherViewModel ─┐
widget/（Glance）                                      ├─ AppServices ─ data/repository ─┬─ data/api（通信）
worker/・notification/（裏側の更新と通知）              ─┘                                └─ data/cache（端末に保存）
```

- `AppServices` が部品を1回だけ作ってつなぐ場所です。通信クライアントは同じ `OkHttpClient` を共有します。
- 画面・ウィジェット・通知は、どれも保存済みの `WeatherSnapshot` を読みます。取得は `WeatherRepository` だけが指示します。
- `data/model` は計算だけで、通信も保存も画面も知りません。判断の決まりごとはここに置き、単体テストを付けます。

## data/

| 場所 | 役割 |
| --- | --- |
| `api/HttpGet.kt` | GETの共通部分（User-Agent、失敗時の文言、1回だけのやり直し） |
| `api/OpenMeteoClient.kt` ほか `OpenMeteo*` | 予報・気温3モデル・地点検索の取得、応答を `WeatherSnapshot` へ変換 |
| `api/JmaAmedasClient.kt` | アメダスの現在気温 |
| `api/DwdStationClient.kt` | ドイツの地点予報（MOSMIX）と観測気温。地点の選び方は `model/GermanStations.kt`、読み取りは `model/Mosmix.kt` |
| `api/JmaRadarClient.kt`、`DwdRadarClient.kt` | 雨雲レーダー。どちらも `RainRadar` で、地点に合うほうを `RainRadars` が選ぶ |
| `api/JmaDisasterClient.kt`、`JmaWarnings.kt`、`JmaOffices.kt` | 警報・注意報・台風 |
| `api/JmaRegionalForecastClient.kt`、`JmaAreaIndex.kt`、`JmaRegionalForecast.kt` | 広域予報。座標から区域を探すのは端末内 |
| `repository/ForecastFetcher.kt` | 1地点分の情報を並行して集め、1つの `WeatherSnapshot` にまとめる |
| `repository/TemperatureConsensusEngine.kt`、`TemperatureAccuracyLedger.kt` | 気温モデルの統合と、当たり具合の記録 |
| `repository/TemperatureBlend.kt`、`GermanTemperatureBlend.kt` | 1時間ごとの混ぜ方。通常と、MOSMIXがあるドイツ |
| `repository/WeatherRepository.kt` | 選択地点の更新・保存、保存地点と設定の変更 |
| `repository/WidgetForecasts.kt` | ウィジェット用の更新。`WidgetHost` の先に実際のウィジェットがある |
| `repository/PlaceSearch.kt` | 地点検索と綴り違いの補正 |
| `cache/WeatherCache.kt`、`WidgetStore.kt` | DataStoreへの保存。ウィジェットは現在地と拠点を別々に持つ |
| `cache/ForecastArchive.kt` | 地点ごとの最後の予報（1地点1ファイル、12地点まで）。取り直す間の表示に使う |

`location/` は測位・地名の取得と、画面を開いている間の更新の間隔。`update/` はAPKの更新です。

## ui/

| 場所 | 役割 |
| --- | --- |
| `WeatherApp.kt` | 許可の確認、起動時の処理、画面とダイアログの出し分け |
| `WeatherViewModel.kt`、`WeatherUiState.kt` | 画面の状態。更新・レーダー・広域予報を、画面が見えている間だけ動かす |
| `home/HomeScreen.kt` | ホームの並び順。中身は1区画1ファイル（`HourlySection.kt`、`TwoWeekSection.kt` など） |
| `home/HourlyStrip.kt`、`HomePresentation.kt`、`HomeText.kt` | 表示する値と文言を決める計算 |
| `home/LocationDialog.kt`、`PlaceReorder.kt` | 地点の検索・選択と、保存地点のドラッグ並べ替え |
| `sky/` | 動く背景（OpenGL）と天気アイコン |
| `place/` | 地名の表示、国旗、街並みの判定 |

| 場所 | 役割 |
| --- | --- |
| `widget/WeatherWidget.kt` など | ホーム画面のウィジェット（Glance） |
| `widget/LockWidgetReceivers.kt`、`LockWidgetContent.kt` | ロック画面のウィジェット（RemoteViews）。表示する値と文言は `lockWidgetContent` だけが決める |

ロック画面に出すための宣言（`widgetCategory="0x2000"`、`samsung.appwidget.monotone.info`、`values/samsung_widget_attrs.xml` の属性）はSamsungが公開していないもので、One UIの更新で変わる可能性があります。値は、対象の端末で動いている利用者のAlarmアプリに合わせています。

`widget/`、`notification/`、`worker/` も同じ考え方で、文言や条件を決める部分（`WeatherAlerts.kt`、`UmbrellaPolicy.kt`、`DaySummary.kt` など）を、Androidに触る部分から分けています。

## 決まりごと

- **今降っているか** は `CurrentCondition.kt` だけが決めます。背景・「今」列・雨雲レーダーの表示は、すべてこの結果を使います。
- **取得できなかった** と **雨なし** を混ぜません。値がないときは `null` のまま運び、画面で「--」にします。
- **雨量が0mmの時間・日には雨・雪のマークを出しません**（くもりにする）。雷と着氷性の雨は残し、「<0.1mm」と書きます。
- **Open-Meteoの降水量・確率・雨の天気コードは「直前の期間」の値** です。`ForecastPeriods.kt` で開始時刻に直してから使います。
- **MOSMIXの降水量・確率も直前の1時間の値** です。アプリのH時はMOSMIXのH+1時を使います（`GermanForecastMerge.kt`）。
- **ドイツの雨の確率はR101だけを使います。** wwPとBright Skyの `precipitation_probability` は高すぎるので使いません。
- **現在地の天気に、古い測位結果を使いません。** 測位できないときは「前回の地点」と表示します。
- **ほかの地点の値を出しません。** 取得を始めたときの地点と、届いたときの選択地点が同じか確かめてから保存・表示します。例外は1つだけで、現在地が動いたときは20km以内の前の予報を「前回の地点」と示して出します（新しい地点のレーダー実況は混ぜません）。
- **古い予報を出すときは必ず取得時刻を示し、観測値を「今」に残しません。** 表示の直前に `ForecastAge.kt` の `agedTo` を通します。
- 気象庁のデータは日本の地点だけで使います。DWDのレーダーはレーダーの範囲内だけ、地点予報と観測はドイツ（`GermanArea.kt`）だけです。

## 変えると端末側に影響するもの

端末に保存・登録されているので、名前を変えると今の設定や通知が引き継がれません。

- `applicationId`、Activity・Receiver・Worker・ウィジェットのクラス名とパッケージ（`LockWidgetTinyReceiver`、`LockWidgetWideReceiver` を含む）
- DataStoreとSharedPreferencesの名前とキー、`@Serializable` クラスの項目名と初期値
- WorkManagerの登録名、通知のチャンネルIDと通知ID
- `WeatherScene` の並び順（背景シェーダーの番号）
