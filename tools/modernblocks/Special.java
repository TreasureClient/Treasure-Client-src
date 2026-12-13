import java.util.*; import net.minecraft.client.model.geom.*; import net.minecraft.client.model.geom.builders.*; import com.mojang.blaze3d.vertex.*; import org.joml.*; import net.minecraft.core.*; import com.mojang.math.Transformation; import net.minecraft.client.renderer.blockentity.*;
public class Special { static java.io.PrintStream o; static Map<String,LayerDefinition> L=new HashMap<>();
 static void model(String layer,String tex,Matrix4f t,boolean statue){ ModelPart r=L.get("minecraft:"+layer).bakeRoot(); if(statue){r.y=0;r.zRot=3.1415927f;}
  r.visit(new PoseStack(),(p,path,i,c)->{ for(var pg:c.polygons){ StringBuilder b=new StringBuilder("Q\t"+tex); for(var v:pg.vertices()){ Vector3f q=p.pose().transformPosition(v.x()/16f,v.y()/16f,v.z()/16f,new Vector3f()); t.transformPosition(q); b.append("\t"+q.x*16+" "+q.y*16+" "+q.z*16+" "+v.u()*16+" "+v.v()*16);} o.println(b);} }); }
 static Matrix4f m(Transformation t){ return new Matrix4f(t.getMatrix()); }
 static Transformation priv(Class<?> c,Direction d) throws Exception { var f=c.getDeclaredField("TRANSFORMATIONS"); f.setAccessible(true); return (Transformation)((Map)f.get(null)).get(d); }
 public static void main(String[] a) throws Exception {
 net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap(); o=new java.io.PrintStream(a[0],"UTF-8");
 for(var e:LayerDefinitions.createRoots().entrySet()) L.put(e.getKey().toString(),e.getValue());
 String[] ox={"","exposed_","weathered_","oxidized_"}, sx={"","_exposed","_weathered","_oxidized"}; Direction[] H={Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST};
 for(int i=0;i<4;i++) for(Direction d:H){ Matrix4f t=m(ChestRenderer.modelTransformation(d)); String f="facing="+d.getName();
   o.println("N\t"+ox[i]+"copper_chest\t"+f+",type=single"); model("chest#main","entity/chest/copper"+sx[i],t,false);
   o.println("N\t"+ox[i]+"copper_chest\t"+f+",type=left"); model("double_chest_left#main","entity/chest/copper"+sx[i]+"_left",t,false);
   o.println("N\t"+ox[i]+"copper_chest\t"+f+",type=right"); model("double_chest_right#main","entity/chest/copper"+sx[i]+"_right",t,false);
   Matrix4f s=m(priv(CopperGolemStatueBlockRenderer.class,d)); String[][] P={{"standing","copper_golem"},{"sitting","copper_golem_sitting"},{"running","copper_golem_running"},{"star","copper_golem_star"}};
   for(String[] p:P){ o.println("N\t"+ox[i]+"copper_golem_statue\tcopper_golem_pose="+p[0]+","+f); model(p[1]+"#main","entity/copper_golem/copper_golem"+sx[i],s,true);} }
 for(Direction d:Direction.values()){ o.println("N\tshulker_box\tfacing="+d.getName()); model("shulker_box#main","entity/shulker/shulker",m(ShulkerBoxRenderer.modelTransform(d)),false);}
 for(Direction d:H){ o.println("N\tdecorated_pot\tfacing="+d.getName()); Matrix4f t=m(priv(DecoratedPotRenderer.class,d)); model("decorated_pot_base#main","entity/decorated_pot/decorated_pot_base",t,false); model("decorated_pot_sides#main","entity/decorated_pot/decorated_pot_side",t,false);
  o.println("N\tpiglin_wall_head\tfacing="+d.getName()); model("piglin_head#main","entity/piglin/piglin",m((Transformation)SkullBlockRenderer.TRANSFORMATIONS.wallTransformation(d)),false); }
 for(int r=0;r<16;r++){ o.println("N\tpiglin_head\trotation="+r); model("piglin_head#main","entity/piglin/piglin",m((Transformation)SkullBlockRenderer.TRANSFORMATIONS.freeTransformations(r)),false); }
 o.println("N\tconduit\t"); model("conduit#shell","entity/conduit/base",m(ConduitRenderer.DEFAULT_TRANSFORMATION),false);
 o.println("N\tbell\t"); model("bell#main","entity/bell/bell_body",new Matrix4f(),false);
 o.close(); System.exit(0);} }
