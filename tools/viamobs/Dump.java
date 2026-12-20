import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * Treasure Client tool: reads official mob shapes and keyframe animations from a Minecraft 26.x
 * client jar (Mojang names) and prints them as JSON, for gen.py to turn into TCViaModelData /
 * TCViaAnimData. Run with the jar and its libraries on the classpath:
 *   java -cp "Dump-dir;minecraft-merged.jar;joml.jar;guava.jar;fastutil.jar;..." Dump layer:Class#method ... anim:Class
 * It only calls the static model and animation builders; it never starts the game.
 */
public class Dump {
    static Object get(Object o, String f) throws Exception {
        Class<?> c = o.getClass();
        while (c != null) {
            try {
                Field fl = c.getDeclaredField(f);
                fl.setAccessible(true);
                return fl.get(o);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(f);
    }

    static float fl(Object o, String f) throws Exception { return ((Number) get(o, f)).floatValue(); }

    static String v3(Object v) throws Exception {
        Method x = v.getClass().getMethod("x"), y = v.getClass().getMethod("y"), z = v.getClass().getMethod("z");
        x.setAccessible(true); y.setAccessible(true); z.setAccessible(true);
        return "[" + x.invoke(v) + "," + y.invoke(v) + "," + z.invoke(v) + "]";
    }

    static void part(StringBuilder sb, String name, Object pd, int parent, int[] counter, boolean firstOut) throws Exception {
        int me = counter[0]++;
        Object pose = get(pd, "partPose");
        if (!firstOut) sb.append(",\n");
        sb.append("{\"name\":\"").append(name).append("\",\"parent\":").append(parent)
          .append(",\"pose\":[").append(fl(pose, "x")).append(',').append(fl(pose, "y")).append(',').append(fl(pose, "z")).append(',')
          .append(fl(pose, "xRot")).append(',').append(fl(pose, "yRot")).append(',').append(fl(pose, "zRot")).append(',')
          .append(fl(pose, "xScale")).append(',').append(fl(pose, "yScale")).append(',').append(fl(pose, "zScale")).append("],\"cubes\":[");
        List<?> cubes = (List<?>) get(pd, "cubes");
        for (int i = 0; i < cubes.size(); i++) {
            Object c = cubes.get(i);
            Object grow = get(c, "grow"), uv = get(c, "texCoord"), ts = get(c, "texScale");
            Set<?> faces = (Set<?>) get(c, "visibleFaces");
            if (i > 0) sb.append(',');
            sb.append("{\"uv\":[").append(fl(uv, "u")).append(',').append(fl(uv, "v")).append("],\"o\":").append(v3(get(c, "origin")))
              .append(",\"d\":").append(v3(get(c, "dimensions"))).append(",\"g\":[").append(fl(grow, "growX")).append(',')
              .append(fl(grow, "growY")).append(',').append(fl(grow, "growZ")).append("],\"m\":").append(get(c, "mirror"))
              .append(",\"ts\":[").append(fl(ts, "u")).append(',').append(fl(ts, "v")).append("],\"faces\":").append(faces.size()).append('}');
        }
        sb.append("]}");
        Map<?, ?> kids = (Map<?, ?>) get(pd, "children");
        for (Map.Entry<?, ?> e : kids.entrySet()) part(sb, (String) e.getKey(), e.getValue(), me, counter, false);
    }

    public static void main(String[] a) throws Exception {
        StringBuilder sb = new StringBuilder("{\n");
        boolean first = true;
        for (String arg : a) {
            if (!first) sb.append(",\n");
            first = false;
            if (arg.startsWith("layer:")) {
                String[] p = arg.substring(6).split("#");
                Method m = Class.forName(p[0]).getDeclaredMethod(p[1]);
                m.setAccessible(true);
                Object layer = m.invoke(null);
                Object mesh = get(layer, "mesh"), mat = get(layer, "material");
                Object root = mesh.getClass().getMethod("getRoot").invoke(mesh);
                sb.append('"').append(arg).append("\":{\"tex\":[").append(get(mat, "xTexSize")).append(',').append(get(mat, "yTexSize")).append("],\"parts\":[\n");
                Map<?, ?> kids = (Map<?, ?>) get(root, "children");
                int[] counter = {0};
                boolean f2 = true;
                for (Map.Entry<?, ?> e : kids.entrySet()) {
                    part(sb, (String) e.getKey(), e.getValue(), -1, counter, f2);
                    f2 = false;
                }
                sb.append("]}");
            } else if (arg.startsWith("anim:")) {
                Class<?> c = Class.forName(arg.substring(5));
                Class<?> targets = Class.forName("net.minecraft.client.animation.AnimationChannel$Targets");
                Class<?> interps = Class.forName("net.minecraft.client.animation.AnimationChannel$Interpolations");
                Object POS = targets.getField("POSITION").get(null), ROT = targets.getField("ROTATION").get(null), SCALE = targets.getField("SCALE").get(null);
                Object LIN = interps.getField("LINEAR").get(null), CAT = interps.getField("CATMULLROM").get(null);
                sb.append('"').append(arg).append("\":{");
                boolean f3 = true;
                for (Field f : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) || !f.getType().getSimpleName().equals("AnimationDefinition")) continue;
                    Object def = f.get(null);
                    if (!f3) sb.append(",\n");
                    f3 = false;
                    sb.append('"').append(f.getName()).append("\":{\"len\":").append(fl(def, "lengthInSeconds")).append(",\"loop\":").append(get(def, "looping")).append(",\"bones\":{");
                    Map<?, ?> bones = (Map<?, ?>) get(def, "boneAnimations");
                    boolean f4 = true;
                    for (Map.Entry<?, ?> e : bones.entrySet()) {
                        if (!f4) sb.append(',');
                        f4 = false;
                        sb.append('"').append(e.getKey()).append("\":[");
                        boolean f5 = true;
                        for (Object ch : (List<?>) e.getValue()) {
                            if (!f5) sb.append(',');
                            f5 = false;
                            Object t = get(ch, "target");
                            sb.append("{\"t\":\"").append(t == POS ? "pos" : t == ROT ? "rot" : t == SCALE ? "scale" : "?").append("\",\"k\":[");
                            Object[] ks = (Object[]) get(ch, "keyframes");
                            for (int i = 0; i < ks.length; i++) {
                                Object in = get(ks[i], "interpolation");
                                if (i > 0) sb.append(',');
                                sb.append("[").append(fl(ks[i], "timestamp")).append(',').append(in == LIN ? 0 : in == CAT ? 1 : -1).append(',')
                                  .append(v3(get(ks[i], "preTarget"))).append(',').append(v3(get(ks[i], "postTarget"))).append(']');
                            }
                            sb.append("]}");
                        }
                        sb.append(']');
                    }
                    sb.append("}}");
                }
                sb.append('}');
            }
        }
        sb.append("\n}\n");
        System.out.print(sb);
    }
}
