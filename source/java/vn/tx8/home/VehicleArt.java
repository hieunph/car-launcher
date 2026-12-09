package vn.tx8.home;
import android.content.Context;
import android.widget.ImageView;
public final class VehicleArt extends ImageView {
    public VehicleArt(Context context) {
        super(context);
        setImageResource(getResources().getIdentifier("mg_hs_white_black_no_plate", "drawable", context.getPackageName()));
        setScaleType(ScaleType.FIT_CENTER); setAdjustViewBounds(true);
        setContentDescription("Render 3D MG HS 2021 trắng, gương ca-lăng logo mâm đen, cùm phanh vàng, không biển số");
    }
}
