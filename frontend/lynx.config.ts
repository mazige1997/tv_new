import { pluginLynxConfig } from '@lynx-js/config-rsbuild-plugin';
import { pluginQRCode } from '@lynx-js/qrcode-rsbuild-plugin';
import { pluginReactLynx } from '@lynx-js/react-rsbuild-plugin';
import { defineConfig } from '@lynx-js/rspeedy';
import { pluginTypeCheck } from '@rsbuild/plugin-type-check';

export default defineConfig({
  // 自定义宿主(newtv APK)走 DevTemplateProvider 的 ETag 轮询重载,
  // 不需要 dev server 注入的 WebSocket HMR client——Lynx 运行时无全局 WebSocket,
  // 注入它只会报 "WebSocket is not found" 并使 bundle 变大。
  dev: {
    hmr: false,
    liveReload: false,
  },
  source: {
    entry: {
      main: './src/index.tsx',
    },
  },
  plugins: [
    // @media 规则需要开启 CSS Rule 编码,供 mobile/TV 视口自适应使用。
    pluginLynxConfig({ enableCSSRule: true }),
    pluginQRCode({
      schema(url) {
        return `${url}?fullscreen=true`;
      },
    }),
    pluginReactLynx(),
    pluginTypeCheck(),
  ],
  output: {
    // Rspeedy 产出 dist/main.lynx.bundle,由 Gradle 任务拷贝到 Android assets。
    distPath: {
      root: 'dist',
    },
  },
});
