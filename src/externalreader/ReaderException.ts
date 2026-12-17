// Java: externalreader/ReaderException.java

/**
 * メソッドが失敗したとき（Promise が reject されたとき）の `code`。Java の `ReaderException` の定数と同じ値。
 *
 * - `E_NOT_INITIALIZED`: その SDK の `initialize()` をまだ呼んでいない
 * - `E_LICENSE_INVALID`: ライセンスキーが不正
 * - `E_ALREADY_READING`: その SDK はすでに読み取り中
 * - `E_INVALID_ARGUMENT`: 引数が足りない・範囲外
 * - `E_INVALID_SOURCE`: `source` が `camera` / `device` 以外
 * - `E_NOT_CONNECTED`: 付属機器につながっていない
 * - `E_ALREADY_CONNECTED`: 付属機器にすでにつながっている（つなぎに行っている）
 * - `E_DEVICE_NOT_FOUND`: 付属機器が見つからない・つながらなかった
 * - `PERMISSION_DENIED`: 権限がない（カメラは `camera`、付属機器は `bluetooth`）
 * - `E_SDK_ERROR`: 上のどれにも当てはまらない SDK のエラー
 */
export type ReaderErrorCode =
  | 'E_NOT_INITIALIZED'
  | 'E_LICENSE_INVALID'
  | 'E_ALREADY_READING'
  | 'E_INVALID_ARGUMENT'
  | 'E_INVALID_SOURCE'
  | 'E_NOT_CONNECTED'
  | 'E_ALREADY_CONNECTED'
  | 'E_DEVICE_NOT_FOUND'
  | 'PERMISSION_DENIED'
  | 'E_SDK_ERROR'

/** reject されたときに届くエラーの形（Java の `call.reject(message, code)`）。 */
export interface ReaderException {
  code: ReaderErrorCode
  message: string
}

/** reject の理由が `ReaderException` の形か確かめる。 */
export const isReaderException = (e: unknown): e is ReaderException =>
  typeof e === 'object' &&
  e !== null &&
  typeof (e as ReaderException).code === 'string' &&
  typeof (e as ReaderException).message === 'string'

/** `ReaderException` を作る（ブラウザ用の実装とテストで使う）。 */
export const readerException = (code: ReaderErrorCode, message: string): Error & ReaderException =>
  Object.assign(new Error(message), { code })
