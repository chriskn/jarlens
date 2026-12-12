/// <reference types="vite/client" />
declare module '*.vue' {
  import type { DefineComponent } from 'vue';
  const component: DefineComponent<object, object, unknown>;
  export default component;
}
declare module 'cytoscape-fcose';
declare module 'cytoscape-dagre';
declare module 'cytoscape-expand-collapse';
