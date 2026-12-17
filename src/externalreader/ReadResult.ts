// Java: externalreader/ReadResult.java
import type { ReaderSource } from './ReaderSource'

/** 形式の名前。Java の `ReadResult.FORMAT_*` と同じ値。SDK 固有の名前は Mapper がここにそろえる。 */
export type ReadFormat = 'qr' | 'ean13' | 'code128' | 'datamatrix' | 'unknown'

/** 1 回分の読み取り結果（イベント `readResult` の中身）。 */
export interface ReadResult {
  /** 読み取った値 */
  value: string
  /** 形式 */
  format: ReadFormat
  /** 読み取った時刻（ISO 8601、UTC）。例: `2026-12-17T00:00:00.123Z` */
  readAt: string
  /** 読み取った SDK */
  source: ReaderSource
  /** 付属機器のときだけ。その機器の ID */
  deviceId?: string
}
