package org.ywzj.midi.structure;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockBone;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockCube;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** OBB 算法基于 AnECanSaiTin 的 HitboxAPI。 */
public record OBB(Vector3f center, Vector3f extents, Quaternionf rotation) {

    public static OBB fromAABB(AABB box) {
        return new OBB(box.getCenter().toVector3f(),
                new Vector3f((float) box.getXsize() / 2, (float) box.getYsize() / 2, (float) box.getZsize() / 2),
                new Quaternionf());
    }

    /** SBM 已将像素坐标及 Bedrock 左手系转换为方块单位及右手系。 */
    public static List<OBB> fromModel(BedrockModel model) {
        List<OBB> result = new ArrayList<>();
        for (BedrockBone bone : model.getBoneMap().values()) {
            if (bone.parent == null || bone.parent.parent == null) {
                collectBone(bone, new Matrix4f(), result);
            }
        }
        return List.copyOf(result);
    }

    private static void collectBone(BedrockBone bone, Matrix4f parent, List<OBB> result) {
        Matrix4f transform = new Matrix4f(parent)
                .translate(bone.x / 16, bone.y / 16, bone.z / 16)
                .rotate(bone.rotation)
                .scale(bone.xScale, bone.yScale, bone.zScale);
        Quaternionf rotation = transform.getUnnormalizedRotation(new Quaternionf()).normalize();
        Vector3f scale = transform.getScale(new Vector3f());
        for (BedrockCube cube : bone.cubes) {
            Vector3f extents = new Vector3f(cube.width(), cube.height(), cube.depth()).mul(scale).mul(0.5f).absolute();
            if (extents.x <= 0 || extents.y <= 0 || extents.z <= 0) {
                continue;
            }
            Vector3f center = new Vector3f(cube.x() + cube.width() / 2,
                    cube.y() + cube.height() / 2, cube.z() + cube.depth() / 2);
            transform.transformPosition(center);
            result.add(new OBB(center, extents, new Quaternionf(rotation)));
        }
        for (BedrockBone child : bone.getChildren()) {
            collectBone(child, transform, result);
        }
    }

    public OBB transform(Vec3 position, Quaternionf entityRotation) {
        Vector3f worldCenter = entityRotation.transform(new Vector3f(center));
        worldCenter.add((float) position.x, (float) position.y, (float) position.z);
        return new OBB(worldCenter, new Vector3f(extents), new Quaternionf(entityRotation).mul(rotation));
    }

    public Vector3f[] getAxes() {
        return new Vector3f[]{
                rotation.transform(new Vector3f(1, 0, 0)),
                rotation.transform(new Vector3f(0, 1, 0)),
                rotation.transform(new Vector3f(0, 0, 1))
        };
    }

    public double distanceToSqr(Vec3 point) {
        Vector3f[] axes = getAxes();
        double distanceSqr = 0;
        for (int i = 0; i < 3; i++) {
            Vector3f axis = axes[i];
            double projection = (point.x - center.x) * axis.x + (point.y - center.y) * axis.y + (point.z - center.z) * axis.z;
            double outside = Math.max(0, Math.abs(projection) - extents.get(i));
            distanceSqr += outside * outside;
        }
        return distanceSqr;
    }

    /** 线段首次进入 OBB 的比例，起点在盒内时为 0，未命中时为正无穷。 */
    public double clipFraction(Vec3 start, Vec3 delta) {
        double enter = 0.0;
        double exit = 1.0;
        Vector3f[] axes = getAxes();
        for (int i = 0; i < 3; i++) {
            Vector3f axis = axes[i];
            double origin = (start.x - center.x) * axis.x + (start.y - center.y) * axis.y + (start.z - center.z) * axis.z;
            double direction = delta.x * axis.x + delta.y * axis.y + delta.z * axis.z;
            double extent = extents.get(i);
            if (Math.abs(direction) < 1.0E-7) {
                if (Math.abs(origin) > extent) {
                    return Double.POSITIVE_INFINITY;
                }
                continue;
            }
            double t1 = (-extent - origin) / direction;
            double t2 = (extent - origin) / direction;
            enter = Math.max(enter, Math.min(t1, t2));
            exit = Math.min(exit, Math.max(t1, t2));
            if (enter > exit) {
                return Double.POSITIVE_INFINITY;
            }
        }
        return enter;
    }

    public Vector3f[] getVertices() {
        Vector3f[] result = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            result[i] = new Vector3f((i & 1) == 0 ? -extents.x : extents.x,
                    (i & 2) == 0 ? -extents.y : extents.y,
                    (i & 4) == 0 ? -extents.z : extents.z).rotate(rotation).add(center);
        }
        return result;
    }

    public static AABB toAABB(List<OBB> obbs) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (OBB obb : obbs) {
            for (Vector3f vertex : obb.getVertices()) {
                minX = Math.min(minX, vertex.x);
                minY = Math.min(minY, vertex.y);
                minZ = Math.min(minZ, vertex.z);
                maxX = Math.max(maxX, vertex.x);
                maxY = Math.max(maxY, vertex.y);
                maxZ = Math.max(maxZ, vertex.z);
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** 从 OBB 指向 AABB 的最小平移向量；无碰撞时返回零向量。 */
    public Vector3f calculateMTV(AABB box) {
        return calculateMTV(box, false);
    }

    /** 琴身底面接触时沿水平方向退出，避免把实体压入地面。 */
    public Vector3f calculateHorizontalMTV(AABB box) {
        return calculateMTV(box, true);
    }

    private Vector3f calculateMTV(AABB box, boolean horizontalOnly) {
        Vector3f aabbCenter = box.getCenter().toVector3f();
        Vector3f aabbExtents = new Vector3f((float) box.getXsize() / 2,
                (float) box.getYsize() / 2, (float) box.getZsize() / 2);
        Vector3f[] axesOBB = getAxes();
        Vector3f[] axesAABB = {new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1)};
        Vector3f[] testAxes = new Vector3f[15];
        System.arraycopy(axesAABB, 0, testAxes, 0, 3);
        System.arraycopy(axesOBB, 0, testAxes, 3, 3);
        int count = 6;
        for (Vector3f aabbAxis : axesAABB) {
            for (Vector3f obbAxis : axesOBB) {
                testAxes[count++] = new Vector3f(aabbAxis).cross(obbAxis);
            }
        }
        float minOverlap = Float.MAX_VALUE;
        Vector3f mtvAxis = new Vector3f();
        for (Vector3f axis : testAxes) {
            if (axis.lengthSquared() < 1e-6f) {
                continue;
            }
            axis.normalize();
            float r1 = Math.abs(axis.x) * aabbExtents.x + Math.abs(axis.y) * aabbExtents.y + Math.abs(axis.z) * aabbExtents.z;
            float r2 = Math.abs(axis.dot(axesOBB[0])) * extents.x
                    + Math.abs(axis.dot(axesOBB[1])) * extents.y + Math.abs(axis.dot(axesOBB[2])) * extents.z;
            float distance = Math.abs(new Vector3f(aabbCenter).sub(center).dot(axis));
            float overlap = r1 + r2 - distance;
            if (overlap <= 0) {
                return new Vector3f();
            }
            if ((!horizontalOnly || Math.abs(axis.y) < 1e-5f) && overlap < minOverlap) {
                minOverlap = overlap;
                mtvAxis.set(axis);
            }
        }
        if (new Vector3f(aabbCenter).sub(center).dot(mtvAxis) < 0) {
            mtvAxis.negate();
        }
        return mtvAxis.mul(minOverlap);
    }

}
