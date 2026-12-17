// Java: externalreader/ReadStateChange.java
import type { ReaderSource } from './ReaderSource'

/** 読み取りの状態。Java の `ReadStateChange.READING` / `STOPPED`。 */
export type ReadState = 'reading' | 'stopped'

/**
 * 読み取りの状態の変化（イベント `readStateChange` の中身）。
 * 切り替えたときは「前の SDK の stopped → 次の SDK の reading」の順で届く。
 */
export interface ReadStateChange {
  source: ReaderSource
  state: ReadState
}
