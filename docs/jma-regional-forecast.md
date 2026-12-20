# 気象庁の広域予報

地点モデルの時間別予報とは別に、選択地点が属する一次細分区域の発表文を掲載する。発表文の内容・意味は変更しない。「雨か雪」を「雨のち雪」に置き換えたり、時間が明記されていない雪に時刻を推定で付けたりしない。表示には区域名・発表時刻・出典リンクが付く。

- 位置照合: 気象庁ホームページの[一次細分区域の境界](https://www.jma.go.jp/bosai/common/const/geojson/class10s.json)と[予報先の対応表](https://www.jma.go.jp/bosai/forecast/const/forecast_area.json)を使用。座標照合は端末内のみ。通信するのは共通ファイルと府県予報区コードで、座標は送らない。領域外・境界で特定できない地点・海外には表示しない。
- 予報: [気象庁ホームページの府県天気予報](https://www.jma.go.jp/bosai/forecast/)向けJSON。公開ウェブサイト用の配信経路であり、安定した外部APIとしての提供契約はない。変更・通信断・時刻の不一致・古い発表では広域カードのみ非表示にし、地点モデルやウィジェットに影響させない。
- 試験資料: `app/src/test/resources/jma-regional/` は出典・照合のため、上記境界・対応表と[東京の公式発表](https://www.jma.go.jp/bosai/forecast/data/forecast/130000.json)（2026-12-20 08:00 JST発表）から東京地方の該当箇所のみ抽出したもの。出典：[気象庁ホームページ利用規約](https://www.jma.go.jp/jma/kishou/info/coment.html)。
