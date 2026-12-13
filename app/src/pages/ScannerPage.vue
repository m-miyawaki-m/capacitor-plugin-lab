<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue'
import { storeToRefs } from 'pinia'
import { useScannerStore } from '@/composition'
import ScannerControls from '@/components/ScannerControls.vue'
import ScanResultList from '@/components/ScanResultList.vue'

const store = useScannerStore()
const { state, sdkVersion, results, lastError, permissionDenied, options, canStart } = storeToRefs(store)

const showError = computed({
  get: () => lastError.value !== null,
  set: (open: boolean) => {
    if (!open) lastError.value = null
  },
})

onMounted(() => store.init(import.meta.env.VITE_SCANNER_LICENSE_KEY ?? ''))
onUnmounted(() => store.dispose())
</script>

<template>
  <v-app-bar color="primary" density="comfortable">
    <v-app-bar-title>Mock Scanner</v-app-bar-title>
    <template #append>
      <span class="me-4 text-body-2">{{ sdkVersion ? `SDK v${sdkVersion}` : 'SDK 未初期化' }}</span>
    </template>
  </v-app-bar>

  <v-main>
    <v-container class="pa-2" max-width="640">
      <ScannerControls
        v-model:options="options"
        :state="state"
        :can-start="canStart"
        :permission-denied="permissionDenied"
        @start="store.start()"
        @stop="store.stop()"
        @clear="store.clear()"
        @request-permission="store.requestPermission()"
      />
      <v-divider />
      <ScanResultList :results="results" />
    </v-container>
  </v-main>

  <v-snackbar v-model="showError" color="error" :timeout="3000" location="top">
    <span data-testid="error">{{ lastError?.code }}: {{ lastError?.message }}</span>
  </v-snackbar>
</template>
