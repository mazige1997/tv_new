package xyz.doikki.videoplayer.render;

import android.content.Context;

/** SurfaceView 渲染工厂,对齐旧项目 SurfaceRenderViewFactory。 */
public class SurfaceRenderViewFactory extends RenderViewFactory {

    public static SurfaceRenderViewFactory create() {
        return new SurfaceRenderViewFactory();
    }

    @Override
    public IRenderView createRenderView(Context context) {
        return new SurfaceRenderView(context);
    }
}
