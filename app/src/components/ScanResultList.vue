<script setup lang="ts">
import type { ScanItem } from '@/domain/scanner'

defineProps<{ results: ScanItem[] }>()

const time = (d: Date) => d.toLocaleTimeString('ja-JP', { hour: '2-digit', minute: '2-digit', second: '2-digit' })
</script>

<template>
  <v-list data-testid="results" density="compact">
    <v-list-item v-if="results.length === 0" title="まだ結果はありません" />
    <v-list-item v-for="r in results" :key="r.id">
      <div class="d-flex ga-3 align-center">
        <span class="text-medium-emphasis">{{ time(r.scannedAt) }}</span>
        <v-icon
          :data-testid="`result-source-${r.source}`"
          :icon="r.source === 'builtin' ? 'mdi-cellphone' : 'mdi-bluetooth'"
          size="small"
          :title="r.source === 'builtin' ? '端末カメラ' : `外部カメラ ${r.deviceId ?? ''}`"
        />
        <v-chip size="x-small" label>{{ r.format.toUpperCase() }}</v-chip>
        <span class="font-weight-medium text-truncate">{{ r.value }}</span>
      </div>
    </v-list-item>
  </v-list>
</template>
