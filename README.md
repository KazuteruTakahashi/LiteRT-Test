# LiteRT-Test

Google の [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) を使い、**端末の中だけで言語モデルを動かしてメモを検索する** Android のサンプルアプリです。
通信もクラウドの API も使わず、メモの内容は端末の外に出ません。

「通常の LLM」と「埋め込みモデル」のどちらも読み込めるので、同じ「関連するメモを探す」という仕事を2つの方式で試して比べられます。

<p>
  <img src="docs/images/app-home.png" alt="ホーム画面。メモの入力欄、検索欄、メモの一覧が並ぶ" width="260">
  <img src="docs/images/search-fruit.png" alt="fruit の意味検索結果。類似度付きでメモが並ぶ" width="260">
</p>

## できること

- **メモの追加・削除** ── メモは端末内の SQLite に保存されます
- **メモの検索** ── 読み込んでいるモデルの種類で、探し方が自動で変わります

  | 読み込んでいるモデル | 探し方 | 内容 |
  |---|---|---|
  | 埋め込みモデル（EmbeddingGemma など） | 意味検索 | メモと検索語をベクトルにして、コサイン類似度が 0.70 以上のメモを近い順に表示 |
  | 通常の LLM（Gemma3 など） | LLM 検索 | メモの一覧を LLM に読ませて、関連するメモの番号を答えさせる |
  | なし | 部分一致検索 | 検索語をそのまま含むメモを表示 |

  意味検索・LLM 検索でも、検索語をそのまま含むメモは必ず結果に入ります。モデルでの検索に失敗したときは、部分一致の結果に切り替わります。
- **モデルの選択・アンロード** ── モデルは APK に含めず、右上のメニューから端末内の `.litertlm` ファイルを選びます。選んだモデルは次回の起動時に自動で読み込まれます

意味検索では、本文に検索語が無くても意味の近いメモが見つかります（例: `fruit` で `kiwi` や `りんごを3個買う`）。英語の検索語で日本語のメモを探すこともできます。

## 必要なもの

- Android Studio（AGP 9.5 / Kotlin 2.4 に対応した版）
- Android 12（API 31）以上の端末またはエミュレータ（arm64）
- LiteRT-LM 形式（`.litertlm`）のモデルファイル（[準備の手順](#モデルファイルの準備)）

## モデルファイルの準備

モデルファイルはリポジトリにも APK にも含まれていないので、各自でダウンロードして端末に置きます。意味検索だけ試すなら埋め込みモデル1つで足ります。比較計測（[テスト](#テスト)）には2つとも必要です。

| 種類 | ファイル | 大きさ | 入手先 |
|---|---|---|---|
| 埋め込みモデル | `embeddinggemma-2-740m.litertlm` | 485MB | [litert-community/embeddinggemma-2-740m-litert-lm](https://huggingface.co/litert-community/embeddinggemma-2-740m-litert-lm) |
| 通常の LLM | `gemma3-1b-it-int4.litertlm` | 584MB | [litert-community/Gemma3-1B-IT](https://huggingface.co/litert-community/Gemma3-1B-IT)（利用規約への同意が必要） |

llama.cpp 用の GGUF 形式のモデルは使えません。

### 1. PC にダウンロードする

Hugging Face の [litert-community](https://huggingface.co/litert-community) から、CPU / GPU 共通版をダウンロードします（`_Google_Tensor_G5` や `_Qualcomm_SM8650` などが付いたファイルは特定チップの NPU 専用なので使いません）。

- **ブラウザの場合** ── 上の表の入手先を開き、「Files and versions」タブで表のファイル名の行にあるダウンロードボタンを押します
- **コマンドの場合** ── Hugging Face の CLI（`pip install -U huggingface_hub` で入る `hf` コマンド）を使います

  ```bash
  hf download litert-community/embeddinggemma-2-740m-litert-lm embeddinggemma-2-740m.litertlm --local-dir ~/Downloads
  ```

  ```bash
  hf download litert-community/Gemma3-1B-IT gemma3-1b-it-int4.litertlm --local-dir ~/Downloads
  ```

Gemma3-1B-IT は、Hugging Face にログインしてモデルのページで利用規約に同意してからでないとダウンロードできません。コマンドで取る場合は、先に `hf auth login` でログインしておきます。

保存先はどこでもかまいませんが、誤ってコミットしないよう、このリポジトリの外に置いてください。

### 2. 端末の Download フォルダに置く

端末またはエミュレータを接続した状態で、`adb push` で送ります（`adb` は Android SDK の `platform-tools` に入っています）。

```bash
adb push ~/Downloads/embeddinggemma-2-740m.litertlm /sdcard/Download/
```

```bash
adb push ~/Downloads/gemma3-1b-it-int4.litertlm /sdcard/Download/
```

比較計測は `/sdcard/Download/` にあるこの2つのファイル名を直接読みに行くので、ファイル名は変えないでください。アプリの画面から選ぶだけなら、置き場所もファイル名も自由です。

### 3. 置けたことを確かめる

```bash
adb shell ls -lh /sdcard/Download/
```

上の表と同じ大きさで表示されれば準備完了です。大きさが小さいときは転送が途中で止まっているので、もう一度 `adb push` してください。

## 動かし方

1. [モデルファイルを準備する](#モデルファイルの準備)
2. アプリをビルドして端末に入れる

   ```bash
   ./gradlew :app:installDebug
   ```

3. アプリを起動し、右上の「モデル選択」からファイルを選ぶ
   - ファイルはアプリ専用の領域にコピーされてから読み込まれます（モデルのコピーとキャッシュの分、端末の空き容量が必要です。LLM では 1GB 以上）
   - 埋め込みモデルを選ぶと、保存済みのメモが自動でベクトル化されます
4. メモを追加し、検索欄に言葉を入れてキーボードの検索キーを押す

## プロジェクトの構成

コードは DDD（ドメイン駆動設計）の考え方で層に分けています。LiteRT-LM を使う部分は `infrastructure` に閉じ込めてあり、検索のルールはモデルの種類を知らずに書かれています。部品の組み立てには Hilt を使っています。

```mermaid
flowchart TB
    P["presentation<br/>画面・ViewModel"] --> A["application<br/>メモ追加・検索・ベクトル化・モデル管理"]
    A --> D["domain<br/>メモ・検索語・ベクトル・検索のルール"]
    I["infrastructure<br/>SQLite・LiteRT-LM・ファイルのコピー"] --> D
    I -.->|約束（インターフェース）を実装| A
    DI["di<br/>Hilt のモジュール（部品の組み立て）"] --> P
    DI --> I
```

```text
app/src/main/java/net/kazuteru/litert_test/
├── presentation/     画面（MainActivity）、画面の状態（MainViewModel・UiState）、一覧の表示
├── application/
│   ├── memo/         メモの追加・削除・一覧取得
│   ├── search/       検索（モデルの種類で探し方を切り替える）
│   ├── embedding/    メモのベクトル化
│   └── model/        モデルの選択・読み込み・起動時の復元・アンロード
├── domain/
│   ├── memo/         メモと、その保存先の約束
│   ├── embedding/    ベクトルと、ベクトルを作る部品の約束
│   └── search/       検索語、検索結果、しきい値と並べ方のルール
├── infrastructure/
│   ├── database/     SQLite への保存
│   ├── litertlm/     LiteRT-LM の呼び出し、モデルに渡す指示文
│   └── modelfile/    選ばれたモデルファイルのコピーと記憶
└── di/               Hilt のモジュール
```

主なファイル:

| ファイル | 役割 |
|---|---|
| [MemoSearchPolicy.kt](app/src/main/java/net/kazuteru/litert_test/domain/search/MemoSearchPolicy.kt) | 類似度のしきい値と、結果の並べ方 |
| [SearchMemosUseCase.kt](app/src/main/java/net/kazuteru/litert_test/application/search/SearchMemosUseCase.kt) | 意味検索・LLM 検索・部分一致検索の切り替え |
| [ModelService.kt](app/src/main/java/net/kazuteru/litert_test/application/model/ModelService.kt) | モデルの選択・読み込み・復元・アンロード |
| [LiteRtLmModel.kt](app/src/main/java/net/kazuteru/litert_test/infrastructure/litertlm/LiteRtLmModel.kt) | LiteRT-LM の `Engine` / `EmbeddingEngine` の呼び出し |
| [SqliteMemoRepository.kt](app/src/main/java/net/kazuteru/litert_test/infrastructure/database/SqliteMemoRepository.kt) | メモとベクトルの保存 |

## 使っている技術

| 項目 | 内容 |
|---|---|
| 言語 | Kotlin 2.4.21 |
| ビルド | AGP 9.5.3、Gradle バージョンカタログ（[libs.versions.toml](gradle/libs.versions.toml)） |
| 対応 OS | minSdk 31 / targetSdk 37 |
| モデルの実行 | LiteRT-LM 0.20.0（`litertlm-android`、CPU で実行） |
| 画面 | View + ViewBinding、Material Components、RecyclerView |
| 非同期処理 | Kotlin Coroutines / Flow |
| 依存性の注入 | Hilt 2.60.1（KSP） |
| 保存 | SQLite |

## テスト

ユニットテスト（端末は不要）:

```bash
./gradlew :app:testDebugUnitTest
```

LLM と埋め込みモデルの比較計測（端末の Download フォルダに上の2つのモデルファイルが必要）。`connectedAndroidTest` は終了時にアプリを削除してデータが消えるので、`am instrument` で1つずつ実行します。

```bash
./gradlew :app:installDebug :app:installDebugAndroidTest
```

```bash
adb shell am instrument -w -e class 'net.kazuteru.litert_test.benchmark.ModelComparisonBenchmark#llm' net.kazuteru.litert_test.test/androidx.test.runner.AndroidJUnitRunner
```

```bash
adb shell am instrument -w -e class 'net.kazuteru.litert_test.benchmark.ModelComparisonBenchmark#embedding' net.kazuteru.litert_test.test/androidx.test.runner.AndroidJUnitRunner
```

```bash
adb shell run-as net.kazuteru.litert_test cat files/benchmark-llm.json
```

## 計測結果

同じメモ12件・検索語8個で2つの方式を比べた結果です（Android エミュレータ、CPU、LiteRT-LM 0.18.0 で計測）。

| | 通常の LLM<br/>Gemma3-1B（int4） | 埋め込みモデル<br/>EmbeddingGemma 2（740M） |
|---|---|---|
| 精度（F1） | 0.18 | **0.80** |
| ピーク時のメモリ | 1,039MB | **320MB** |
| 1回の検索にかかる時間 | 683ms | **40ms** |

検索のような仕事では、埋め込みモデルのほうが速く・軽く・正確でした。小さなデータでの比較なので、傾向をつかむ目安として見てください。

## 関連資料

- [docs/benchmark/](docs/benchmark/) ── 計測の生の結果（JSON）
