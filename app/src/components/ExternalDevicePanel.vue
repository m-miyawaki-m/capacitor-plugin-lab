<script setup lang="ts">
import type { ConnectionState, ExternalDevice } from '@/domain/scanner'

// 外部カメラ（BLE）を探して、つなぐ・切るための部品。外部カメラを選んでいるときだけ出す。
defineProps<{
  devices: ExternalDevice[]
  discovering: boolean
  connection: { state: ConnectionState; deviceId: string | null }
  /** 外部カメラの SDK が初期化できているか */
  ready: boolean
}>()

const emit = defineEmits<{
  discover: []
  connect: [deviceId: string]
  disconnect: []
}>()

const connectionColor: Record<ConnectionState, string> = {
  disconnected: 'grey',
  connecting: 'info',
  connected: 'success',
}
const connectionLabel: Record<ConnectionState, string> = {
  disconnected: '未接続',
  connecting: '接続中…',
  connected: '接続済み',
}
</script>

<template>
  <v-card variant="tonal" class="mx-4 mb-3">
    <v-card-text class="d-flex flex-column ga-2">
      <div class="d-flex align-center ga-2">
        <span>接続:</span>
        <v-chip data-testid="connection" :color="connectionColor[connection.state]" size="small">
          {{ connectionLabel[connection.state] }}
        </v-chip>
        <span v-if="connection.deviceId" class="text-body-2 text-medium-emphasis">{{ connection.deviceId }}</span>
        <v-spacer />
        <v-btn
          v-if="connection.state === 'disconnected'"
          data-testid="discover"
          size="small"
          prepend-icon="mdi-magnify"
          :loading="discovering"
          :disabled="!ready"
          @click="emit('discover')"
        >
          探す
        </v-btn>
        <v-btn v-else data-testid="disconnect" size="small" prepend-icon="mdi-link-off" @click="emit('disconnect')">
          切断
        </v-btn>
      </div>

      <v-list v-if="connection.state === 'disconnected' && devices.length > 0" data-testid="devices" density="compact">
        <v-list-item v-for="d in devices" :key="d.id" :title="d.name" :subtitle="`${d.id}（${d.rssi} dBm）`">
          <template #append>
            <v-btn :data-testid="`connect-${d.id}`" size="small" variant="text" color="primary" @click="emit('connect', d.id)">
              接続
            </v-btn>
          </template>
        </v-list-item>
      </v-list>
    </v-card-text>
  </v-card>
</template>
