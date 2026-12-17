<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue'
import { storeToRefs } from 'pinia'
import { useReaderStore } from '@/stores/reader'
import ReaderControls from '@/components/ReaderControls.vue'
import DevicePanel from '@/components/DevicePanel.vue'
import ReadResultList from '@/components/ReadResultList.vue'

const store = useReaderStore()
const {
  sdkInfo,
  initialized,
  selectedSource,
  reading,
  results,
  lastError,
  permissionDenied,
  devices,
  finding,
  connecting,
  connection,
  canStart,
} = storeToRefs(store)

const source = computed({
  get: () => selectedSource.value,
  set: (s) => store.selectSource(s),
})

const versionText = computed(() =>
  sdkInfo.value ? `カメラ ${sdkInfo.value.camera} / 付属機器 ${sdkInfo.value.device}` : 'SDK 未確認',
)

const showError = computed({
  get: () => lastError.value !== null,
  set: (open: boolean) => {
    if (!open) lastError.value = null
  },
})

onMounted(() =>
  store.init({
    camera: import.meta.env.VITE_CAMERA_SDK_LICENSE_KEY ?? '',
    device: import.meta.env.VITE_DEVICE_SDK_LICENSE_KEY ?? '',
  }),
)
onUnmounted(() => store.dispose())
</script>

<template>
  <v-app-bar color="primary" density="comfortable">
    <v-app-bar-title>ExternalReader</v-app-bar-title>
    <template #append>
      <span data-testid="sdk-versions" class="me-4 text-body-2">{{ versionText }}</span>
    </template>
  </v-app-bar>

  <v-main>
    <v-container class="pa-2" max-width="640">
      <ReaderControls
        v-model:source="source"
        :reading="reading"
        :can-start="canStart"
        :permission-denied="permissionDenied"
        @start="store.start()"
        @stop="store.stop()"
        @clear="store.clear()"
        @request-permission="store.requestPermission()"
      />
      <DevicePanel
        v-if="selectedSource === 'device'"
        :devices="devices"
        :finding="finding"
        :connecting="connecting"
        :connection="connection"
        :ready="initialized.device"
        @find="store.findDevices()"
        @connect="(id) => store.connect(id)"
        @disconnect="store.disconnect()"
      />
      <v-divider />
      <ReadResultList :results="results" />
    </v-container>
  </v-main>

  <v-snackbar v-model="showError" color="error" :timeout="3000" location="top">
    <span data-testid="error">{{ lastError?.code }}: {{ lastError?.message }}</span>
  </v-snackbar>
</template>
