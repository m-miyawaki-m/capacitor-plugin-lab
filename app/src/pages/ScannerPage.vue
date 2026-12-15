<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue'
import { storeToRefs } from 'pinia'
import { useScannerStore } from '@/composition'
import ScannerControls from '@/components/ScannerControls.vue'
import ExternalDevicePanel from '@/components/ExternalDevicePanel.vue'
import ScanResultList from '@/components/ScanResultList.vue'

const store = useScannerStore()
const {
  state,
  activeSource,
  selectedSource,
  sdkVersions,
  results,
  lastError,
  permissionDenied,
  options,
  devices,
  discovering,
  connection,
  canStart,
} = storeToRefs(store)

const source = computed({
  get: () => selectedSource.value,
  set: (s) => store.selectSource(s),
})

const versionText = computed(() => {
  const v = (x: string | null) => (x ? `v${x}` : '未初期化')
  return `端末 ${v(sdkVersions.value.builtin)} / 外部 ${v(sdkVersions.value.external)}`
})

const showError = computed({
  get: () => lastError.value !== null,
  set: (open: boolean) => {
    if (!open) lastError.value = null
  },
})

onMounted(() =>
  store.init({
    builtin: import.meta.env.VITE_SCANNER_LICENSE_KEY ?? '',
    external: import.meta.env.VITE_EXTERNAL_SCANNER_LICENSE_KEY ?? '',
  }),
)
onUnmounted(() => store.dispose())
</script>

<template>
  <v-app-bar color="primary" density="comfortable">
    <v-app-bar-title>Mock Scanner</v-app-bar-title>
    <template #append>
      <span data-testid="sdk-versions" class="me-4 text-body-2">{{ versionText }}</span>
    </template>
  </v-app-bar>

  <v-main>
    <v-container class="pa-2" max-width="640">
      <ScannerControls
        v-model:options="options"
        v-model:source="source"
        :state="state"
        :active-source="activeSource"
        :can-start="canStart"
        :permission-denied="permissionDenied"
        @start="store.start()"
        @stop="store.stop()"
        @clear="store.clear()"
        @request-permission="store.requestPermission()"
      />
      <ExternalDevicePanel
        v-if="selectedSource === 'external'"
        :devices="devices"
        :discovering="discovering"
        :connection="connection"
        :ready="sdkVersions.external !== null"
        @discover="store.discover()"
        @connect="(id) => store.connect(id)"
        @disconnect="store.disconnect()"
      />
      <v-divider />
      <ScanResultList :results="results" />
    </v-container>
  </v-main>

  <v-snackbar v-model="showError" color="error" :timeout="3000" location="top">
    <span data-testid="error">{{ lastError?.code }}: {{ lastError?.message }}</span>
  </v-snackbar>
</template>
