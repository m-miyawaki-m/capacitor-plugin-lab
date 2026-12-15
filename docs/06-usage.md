# 06. プラグインの呼び出し方

このリポジトリの `app/` は層を分けているので、「結局どう呼べば動くのか」が見えにくくなっています。ここでは、まず **画面 1 つから直接呼ぶ最小の例** を示し、そのあとで、なぜ `app/` では層を分けているのかを説明します。

API の一覧は [plugin/README.md](../plugin/README.md)（`definitions.ts` のコメントから自動生成）にあります。

## 1. 組み込み

```powershell
# 1. プラグインをビルドする（app は plugin/dist を参照するので先に）
cd plugin
npm install
npm run build
cd ..

# 2. アプリ（このリポジトリでは app/package.json に file:../plugin と書いてある）
cd app
npm install
npm run build          # cap sync は app/dist（webDir）が必要
npx cap sync android
```

- `npx cap sync` が、`node_modules` にあるプラグインの Android 部分を、アプリの Android プロジェクトに登録します（`app/android/capacitor.settings.gradle` と `capacitor.build.gradle` が書き換わる）。
- npm で配るプラグインは **自動で登録されます**。`MainActivity.java` に何かを書く必要はありません（アプリの中に直接書いた「ローカルプラグイン」だけは `registerPlugin(...)` が必要です）。

## 2. 最小の例（Vue の画面 1 つ）

```vue
<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { MockScanner, type ScanResultEvent } from 'capacitor-mock-scanner'

const results = ref<ScanResultEvent[]>([])
const state = ref('idle')
const error = ref('')

onMounted(async () => {
  // ① 先にイベントを受け取る準備をする（await する）
  await MockScanner.addListener('scanResult', (r) => results.value.unshift(r))
  await MockScanner.addListener('scanError', (e) => (error.value = `${e.code}: ${e.message}`))
  await MockScanner.addListener('scanStateChange', (s) => (state.value = s.state))

  // ② 初期化（ライセンスキー）
  try {
    await MockScanner.initialize({ source: 'builtin', licenseKey: 'MOCK-LAB-0001' })
  } catch (e: any) {
    error.value = `${e.code}: ${e.message}` // E_LICENSE_INVALID など
  }
})

async function start() {
  // ③ 権限 → ④ 開始
  const perm = await MockScanner.requestPermissions({ permissions: ['camera'] })
  if (perm.camera !== 'granted') {
    error.value = 'カメラの許可がありません'
    return
  }
  try {
    await MockScanner.startScan({ source: 'builtin', intervalMs: 1000, errorRate: 0.1 })
  } catch (e: any) {
    error.value = `${e.code}: ${e.message}`
  }
}

// ⑤ 停止
const stop = () => MockScanner.stopScan()

// ⑥ 後片付け
onUnmounted(() => MockScanner.removeAllListeners())
</script>

<template>
  <p>状態: {{ state }} {{ error }}</p>
  <button @click="start">開始</button>
  <button @click="stop">停止</button>
  <ul>
    <li v-for="r in results" :key="r.scannedAt + r.value">{{ r.format }} {{ r.value }}</li>
  </ul>
</template>
```

## 3. 呼び出しのルール

| ルール | 理由 |
|---|---|
| `addListener` は `startScan` より **前に**、`await` して登録する | 登録が間に合わないと、最初のイベントを取りこぼします |
| 失敗は `try/catch` で受け、`e.code` で分ける | ネイティブの `call.reject(message, code)` がそのまま届きます |
| `startScan` の前に `requestPermissions` を呼ぶ | 権限がないと `PERMISSION_DENIED` で失敗します（プラグインが最後に必ず確認します） |
| 画面を閉じるときは `removeAllListeners` | 残ったリスナーが、次に開いた画面と重複して結果が 2 件ずつ届く原因になります |
| アプリが裏に回ると止まる。前面に戻っても再開しない | `scanStateChange` の `stopped` を見て、画面で「開始」をもう一度押してもらいます |
| `scanError` が来ても読み取りは続く | 一時的なエラーなので、表示だけして止めません |

## 4. このリポジトリの app ではなぜ層を分けているか

上の最小の例は動きますが、画面がプラグインを直接呼んでいます。この形には次の問題があります。

- 実物の SDK に替えたときにイベントやエラーの形が変わると、**すべての画面を直す** 必要がある
- 画面のテストで、プラグイン（ネイティブ）を偽物に差し替えにくい
- 連打の防止、結果の件数の上限、入力チェックが、画面ごとにばらばらに書かれる

そこで `app/` では、次のように分けています（詳しくは [01-architecture.md](01-architecture.md)）。

```
画面（ScannerPage.vue）        … 表示と操作だけ
  ↓ useScannerStore()
store（stores/scanner.ts）     … 状態・連打防止・入力チェック・上限 100 件
  ↓ ScannerPort（domain/scanner.ts のインターフェース）
アダプター（infrastructure/capacitorScannerAdapter.ts） … プラグインを呼ぶのはここだけ
  ↓
capacitor-mock-scanner
```

小さな試作なら最小の例の形で十分です。本番のアプリに組み込むなら、層を分ける形をおすすめします。
