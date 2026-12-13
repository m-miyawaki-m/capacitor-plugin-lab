// 部品の組み立て場所（コンポジションルート）。
// 「どのポートの実装を使うか」を決めるのはここだけ。画面は useScannerStore だけを使う。
import { createCapacitorScannerPort } from '@/infrastructure/capacitorScannerAdapter'
import { defineScannerStore } from '@/stores/scanner'

export const useScannerStore = defineScannerStore(createCapacitorScannerPort())
