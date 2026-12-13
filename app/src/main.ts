import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { createAppVuetify } from './plugins/vuetify'

createApp(App).use(createPinia()).use(createAppVuetify()).mount('#app')
