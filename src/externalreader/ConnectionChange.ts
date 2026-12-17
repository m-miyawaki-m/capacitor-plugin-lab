// Java: externalreader/ConnectionChange.java

/** 接続の状態。Java の `ConnectionChange.CONNECTED` / `DISCONNECTED`。 */
export type ConnectionState = 'connected' | 'disconnected'

/** 切れた理由。Java の `ConnectionChange.REASON_REQUESTED` / `REASON_LINK_LOST`。 */
export type DisconnectReason = 'requested' | 'linkLost'

/** 付属機器の接続の変化（イベント `connectionChange` の中身）。 */
export interface ConnectionChange {
  state: ConnectionState
  deviceId: string
  /** 切れたときだけ */
  reason?: DisconnectReason
}
