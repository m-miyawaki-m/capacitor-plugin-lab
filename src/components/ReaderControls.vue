<script setup lang="ts">
import type { ReaderSource } from '@/externalreader'

defineProps<{
  /** 読み取り中の SDK（止まっていれば null） */
  reading: ReaderSource | null
  canStart: boolean
  permissionDenied: boolean
}>()

const source = defineModel<ReaderSource>('source', { required: true })

const emit = defineEmits<{
  start: []
  stop: []
  clear: []
  requestPermission: []
}>()

const sourceLabel: Record<ReaderSource, string> = { camera: 'カメラ', device: '付属機器' }
</script>

<template>
  <v-card variant="flat">
    <v-card-text class="d-flex flex-column ga-3">
      <v-btn-toggle v-model="source" data-testid="source" mandatory density="comfortable" color="primary" divided>
        <v-btn value="camera" data-testid="source-camera" prepend-icon="mdi-camera">カメラ</v-btn>
        <v-btn value="device" data-testid="source-device" prepend-icon="mdi-bluetooth">付属機器</v-btn>
      </v-btn-toggle>

      <div class="d-flex align-center ga-2">
        <span>状態:</span>
        <v-chip data-testid="state" :color="reading ? 'success' : 'grey'" size="small" prepend-icon="mdi-circle-medium">
          {{ reading ? `${sourceLabel[reading]}で読み取り中` : '停止中' }}
        </v-chip>
      </div>

      <div class="d-flex flex-wrap ga-2">
        <v-btn data-testid="start" color="primary" :disabled="!canStart" prepend-icon="mdi-play" @click="emit('start')">
          開始
        </v-btn>
        <v-btn data-testid="stop" :disabled="reading === null" prepend-icon="mdi-stop" @click="emit('stop')">
          停止
        </v-btn>
        <v-btn data-testid="clear" variant="text" prepend-icon="mdi-delete-sweep" @click="emit('clear')">クリア</v-btn>
        <v-btn
          v-if="permissionDenied"
          data-testid="request-permission"
          color="warning"
          variant="tonal"
          :prepend-icon="source === 'camera' ? 'mdi-camera' : 'mdi-bluetooth'"
          @click="emit('requestPermission')"
        >
          許可を求める
        </v-btn>
      </div>
    </v-card-text>
  </v-card>
</template>
