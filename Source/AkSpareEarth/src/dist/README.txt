==============================================================
 AK Spare Earth  バージョン @VERSION@
 Minecraft Java Edition 26.4 / Fabric
==============================================================

資源集め専用の使い捨てワールド「資源ワールド」を、遊んでいる途中に作る Mod です。
資源ワールドは作るたびに地形（シード値）が変わり、決まったタイミングで消えて作り直されます。
本来のワールドを掘り荒らさずに、鉱石や木材を集められます。

 - 資源ワールド：標準のオーバーワールドの地形（アンプリファイドなどにも変えられる）。
   ワールドボーダーは直径 10,000 ブロック。作るたびに新しいシード値になる
 - 資源ネザー・資源エンド（ドラゴンのいない外側の島）もある
 - 入場用ポータル：ネザーポータルの枠の素材違い。火をつけると緑に光る
 - 帰還用ポータル：資源ワールドの出現位置に自動でできる。壊せない
 - 消えるタイミングを選べる：作ってから 1 日（既定。時間は変えられる）・全員いなくなって 60 秒後・
   サーバーを止めた時・毎日決まった時刻・コマンドを打った時だけ
 - 滞在時間の制限：90 分（実時間）で戻される。残り時間はボスバーに出る。
   入り直すと続きから数え、外にいる間に同じだけ回復する
 - 資源ワールドでログオフした・ワールドを閉じた・落ちた時は、次に入った時に元の場所にいる
 - 持ち物・エンダーチェスト・経験値は持ち帰れる
 - 日本語・英語


■ 動作環境
 - Minecraft Java Edition 26.4
 - Fabric Loader 0.20.1 以上
 - Fabric API（必須）
 - Java 25 以上（Minecraft のランチャーに含まれています）
 - Mod Menu と YetAnotherConfigLib（YACL）（任意。入れるとゲーム内の設定画面が使えます）
 - JourneyMap（任意。入れていると、資源ワールドでは地図とミニマップを使えなくします。26.4 版が出てから）
 - シングルプレイ・マルチプレイ
   マルチプレイではサーバーに入れれば動きます。クライアントにも入れると、
   ポータルの色・英語の表示・設定画面が使えます（入れていない人には、ポータルは紫、文は日本語で出ます）


■ 導入方法
 1. Fabric Loader をインストールし、Minecraft 26.4 の Fabric の起動構成を作る
 2. Fabric API を mods フォルダに入れる
 3. この zip の中の ak_spare_earth-@VERSION@.jar を mods フォルダに入れる
    （古いバージョンの jar（ak_spare_earth-*.jar）が mods フォルダにあれば、先に消してください）
 4. （任意）Mod Menu と YACL を mods フォルダに入れる
 5. Fabric の起動構成で Minecraft を起動する

 mods フォルダの場所（Windows の既定）：%APPDATA%\.minecraft\mods


■ 遊び方（かんたんに）
 1. 入場用ポータルを組む：上辺・下辺をネザライトブロック、左辺・右辺をダイヤブロックにし、
    火をつける（四隅は要りません。大きさはネザーポータルと同じ範囲で自由）

        N N        N：ネザライトブロック
      D . . D      D：ダイヤブロック
      D . . D      .：ポータル（火をつける）
      D . . D      いちばん小さい形で、ネザライトブロック 4・ダイヤブロック 6
        N N

 2. ポータルに入ると資源ワールドへ。コマンド /akspareearth enter でも入れます
 3. 戻る時は、出現位置の帰還用ポータルに入るか、/akspareearth leave
    （入った場所 → リスポーン地点 → ワールドのスポーン地点 の順に、使える所へ戻ります）

 - 資源ネザー：左辺・右辺を「古代の残骸」にした枠（中は赤）。/akspareearth enter nether
 - 資源エンド：左辺・右辺を「紫珀ブロック」にした枠を、本来のワールドのエンドで組む（中は薄い黄色）。
   /akspareearth enter end
 - /akspareearth info で、世代・消える予定・残りの滞在時間が見られます


■ 気をつけること
 - 資源ワールドに置いたブロック・チェストの中身・落ちているアイテム・連れて行った動物や乗り物は、
   資源ワールドが消える時に一緒に消えます。資源ワールドで死んで落とした持ち物も守りません
 - エンダーパールでは資源ワールドに入れません
 - 資源ワールドのベッドではリスポーン地点を決められません（設定で変えられます）。1 人でも寝れば朝になります


■ コマンド
 /akspareearth enter [nether|end]          資源ワールドに入る（まだ無ければ作る）
 /akspareearth leave                       元の場所へ戻る
 /akspareearth info [nether|end]           世代・作った日時・消える予定・中にいる人数
 /akspareearth reset [nether|end] [seed]   今の資源ワールドを消して作り直す（権限 2）
 /akspareearth reset [nether|end] cancel   消える予告の途中なら、取り消す（権限 2）
 /akspareearth name [nether|end] [名前]    今の世代に名前を付ける（権限 2）
 /akspareearth lifetime [nether|end] <分>  今の世代を、その分数のあとに消す（default で設定どおり。権限 2）
 /akspareearth stay [nether|end] <プレイヤー> <±分>  その人がいられる時間を変える（権限 2）
 /akspareearth reload                      設定ファイルを読み直す（権限 2）


■ 設定
 - 設定ファイル：.minecraft\config\ak_spare_earth.json
   （初回起動時に書き出されます。サーバーではサーバーの config フォルダ。直接書き換えた時は /akspareearth reload）
 - Mod Menu と YACL を入れていれば、Mod 一覧の「設定」ボタンから変更できます
 - 主な項目：
   deletionTiming      （既定 INTERVAL）消えるタイミング（ON_EMPTY・ON_SERVER_STOP・INTERVAL・DAILY・MANUAL）
   stayLimitMinutes    （既定 90）      一度に入っていられる時間（分、実時間。0 で制限しない）
   stayCarryOver       （既定 true）    入り直した時、続きから数える（false なら 0 から）
   stayRecoveryPercent （既定 100）     外にいる 1 分で滞在時間が戻る割合（%）
   worldBorderDiameter （既定 10000）   ワールドボーダーの直径（次の世代から）
   terrainPreset       （既定 minecraft:normal）地形の種類（minecraft:amplified・minecraft:large_biomes など。次の世代から）
   netherEnabled・endEnabled（既定 true）資源ネザー・資源エンドを使うか
   資源ネザー・資源エンドの項目は、頭に nether・end が付きます（例 netherStayLimitMinutes）
 - 全部の項目は配布ページを見てください


■ 注意
 - ワールドのバックアップを取ってから導入してください
 - ベータ版（0.x）です。2 人以上で遊ぶマルチプレイ・専用サーバーでは、まだ十分に試していません
   不具合があれば配布ページでお知らせください


■ ライセンス
 GNU Lesser General Public License v2.1（LGPL-2.1-only）
 全文は同梱の LICENSE を参照してください。

 このファイルの内容は、配布ページの説明と同じです。最新の情報は配布ページを確認してください。
