// ExternalReader プラグインの入り口。アプリからはこのファイルだけを import する。
//   import { ExternalReader } from '@/externalreader'
//
// Android では Java の ExternalReaderPlugin（@CapacitorPlugin(name = "ExternalReader")）につながる。
// ブラウザでは ExternalReaderWeb（Java の空実装と同じ動き）が使われる。
import { registerPlugin } from '@capacitor/core'
import type { ExternalReaderPlugin } from './ExternalReaderPlugin'

// Web 実装は 1 つだけ作る（読み込み中に同時に呼ばれても、同じインスタンスを返す）。
let webInstance: Promise<import('./ExternalReaderWeb').ExternalReaderWeb> | undefined

export const ExternalReader = registerPlugin<ExternalReaderPlugin>('ExternalReader', {
  web: () => (webInstance ??= import('./ExternalReaderWeb').then((m) => new m.ExternalReaderWeb())),
})

export type * from './ConnectionChange'
export type * from './DeviceInfo'
export type * from './ExternalReaderPlugin'
export type * from './ReadError'
export type * from './ReadResult'
export type * from './ReadStateChange'
export type * from './SdkInfo'
export * from './ReaderException'
export * from './ReaderSource'
