import { createApp, type Component } from 'vue';
import './styles/tokens.css';
import './styles/base.css';

/** Every page entry calls this with its root component; one bundle per page (26-CONTEXT correction 2). */
export function mountPage(root: Component): void {
  createApp(root).mount('#app');
}
