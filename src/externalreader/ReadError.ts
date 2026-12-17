// Java: externalreader/ReadError.java
import type { ReaderErrorCode } from './ReaderException'
import type { ReaderSource } from './ReaderSource'

/**
 * 読み取り中の一時的なエラー（イベント `readError` の中身）。来ても読み取りは止まらない。
 *
 * `code` は `E_READ_FAILED`（一時的に読み取れなかった。Java の `ReadError.READ_FAILED`）か、`ReaderErrorCode` のどれか。
 */
export interface ReadError {
  source: ReaderSource
  code: 'E_READ_FAILED' | ReaderErrorCode
  message: string
}
