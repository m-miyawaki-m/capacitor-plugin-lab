<script setup lang="ts">
import type { ConnectionState, DeviceInfo } from '@/externalreader'

// 付属機器を探して、つなぐ・切るための部品。付属機器を選んでいるときだけ出す。
defineProps<{
  devices: DeviceInfo[]
  finding: boolean
  connecting: boolean
  connection: { state: ConnectionState; deviceId: string | null }
  /** 付属機器用 SDK が初期化できているか */
  ready: boolean
}>()

const emit = defineEmits<{
  find: []
  connect: [deviceId: string]
  disconnect: []
}>()
</script>

<template>
  <v-card variant="tonal" class="mx-4 mb-3">
    <v-card-text class="d-flex flex-column ga-2">
      <div class="d-flex align-center ga-2">
        <span>接続:</span>
        <v-chip data-testid="connection" :color="connection.state === 'connected' ? 'success' : 'grey'" size="small">
          {{ connection.state === 'connected' ? '接続済み' : connecting ? '接続中…' : '未接続' }}
        </v-chip>
        <span v-if="connection.deviceId" class="text-body-2 text-medium-emphasis">{{ connection.deviceId }}</span>
        <v-spacer />
        <v-btn
          v-if="connection.state === 'disconnected'"
          data-testid="find"
          size="small"
          prepend-icon="mdi-magnify"
          :loading="finding"
          :disabled="!ready"
          @click="emit('find')"
        >
          探す
        </v-btn>
        <v-btn v-else data-testid="disconnect" size="small" prepend-icon="mdi-link-off" @click="emit('disconnect')">
          切断
        </v-btn>
      </div>

      <v-list v-if="connection.state === 'disconnected' && devices.length > 0" data-testid="devices" density="compact">
        <v-list-item
          v-for="d in devices"
          :key="d.deviceId"
          :title="d.name"
          :subtitle="`${d.deviceId}（${d.rssi} dBm）`"
        >
          <template #append>
            <v-btn
              :data-testid="`connect-${d.deviceId}`"
              size="small"
              variant="text"
              color="primary"
              :loading="connecting"
              @click="emit('connect', d.deviceId)"
            >
              接続
            </v-btn>
          </template>
        </v-list-item>
      </v-list>
    </v-card-text>
  </v-card>
</template>
