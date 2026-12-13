<script setup lang="ts">
import type { ScannerState, ScanOptions } from '@/domain/scanner'

defineProps<{
  state: ScannerState
  canStart: boolean
  permissionDenied: boolean
}>()

const options = defineModel<ScanOptions>('options', { required: true })

const emit = defineEmits<{
  start: []
  stop: []
  clear: []
  requestPermission: []
}>()

const stateColor: Record<ScannerState, string> = { idle: 'grey', scanning: 'success', stopped: 'warning' }
</script>

<template>
  <v-card variant="flat">
    <v-card-text class="d-flex flex-column ga-3">
      <div class="d-flex align-center ga-2">
        <span>状態:</span>
        <v-chip data-testid="state" :color="stateColor[state]" size="small" prepend-icon="mdi-circle-medium">
          {{ state.toUpperCase() }}
        </v-chip>
      </div>

      <div class="d-flex flex-wrap ga-2">
        <v-btn data-testid="start" color="primary" :disabled="!canStart" prepend-icon="mdi-play" @click="emit('start')">
          開始
        </v-btn>
        <v-btn data-testid="stop" :disabled="state !== 'scanning'" prepend-icon="mdi-stop" @click="emit('stop')">
          停止
        </v-btn>
        <v-btn data-testid="clear" variant="text" prepend-icon="mdi-delete-sweep" @click="emit('clear')">クリア</v-btn>
        <v-btn
          v-if="permissionDenied"
          data-testid="request-permission"
          color="warning"
          variant="tonal"
          prepend-icon="mdi-camera"
          @click="emit('requestPermission')"
        >
          許可を求める
        </v-btn>
      </div>

      <div class="d-flex ga-3">
        <v-text-field
          v-model.number="options.intervalMs"
          label="間隔(ms)"
          type="number"
          min="100"
          step="100"
          density="compact"
          hide-details
          :disabled="state === 'scanning'"
        />
        <v-text-field
          v-model.number="options.errorRate"
          label="エラー率"
          type="number"
          min="0"
          max="1"
          step="0.1"
          density="compact"
          hide-details
          :disabled="state === 'scanning'"
        />
      </div>
    </v-card-text>
  </v-card>
</template>
