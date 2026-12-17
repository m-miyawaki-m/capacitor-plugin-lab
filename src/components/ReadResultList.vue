<script setup lang="ts">
import type { ResultRow } from '@/stores/reader'

defineProps<{ results: ResultRow[] }>()

const time = (iso: string) =>
  new Date(iso).toLocaleTimeString('ja-JP', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
</script>

<template>
  <v-list data-testid="results" density="compact">
    <v-list-item v-if="results.length === 0" title="まだ結果はありません" />
    <v-list-item v-for="r in results" :key="r.id">
      <div class="d-flex ga-3 align-center">
        <span class="text-medium-emphasis">{{ time(r.readAt) }}</span>
        <v-icon
          :data-testid="`result-source-${r.source}`"
          :icon="r.source === 'camera' ? 'mdi-camera' : 'mdi-bluetooth'"
          size="small"
          :title="r.source === 'camera' ? 'カメラ' : `付属機器 ${r.deviceId ?? ''}`"
        />
        <v-chip size="x-small" label>{{ r.format.toUpperCase() }}</v-chip>
        <span class="font-weight-medium text-truncate">{{ r.value }}</span>
      </div>
    </v-list-item>
  </v-list>
</template>
