import { pluginLynxConfig } from '@lynx-js/config-rsbuild-plugin';
import { pluginQRCode } from '@lynx-js/qrcode-rsbuild-plugin';
import { pluginReactLynx } from '@lynx-js/react-rsbuild-plugin';
import { defineConfig } from '@lynx-js/rspeedy';
import { pluginTypeCheck } from '@rsbuild/plugin-type-check';

export default defineConfig({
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
