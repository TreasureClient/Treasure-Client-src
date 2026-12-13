import java.util.*; import net.minecraft.client.model.geom.*; import net.minecraft.client.model.geom.builders.*; import com.mojang.blaze3d.vertex.*; import org.joml.*;
public class Layers { public static void main(String[] a) throws Exception {
 net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
 java.io.PrintStream o=new java.io.PrintStream(a[0],"UTF-8");
 for(var e:LayerDefinitions.createRoots().entrySet()){ String n=e.getKey().toString(); if(!n.matches(".*(chest|shulker_box|decorated_pot|conduit|bell|piglin_head|copper_golem).*")) continue;
  ModelPart r=e.getValue().bakeRoot(); o.println("L "+n);
  r.visit(new PoseStack(),(p,path,i,c)->{ o.println(" C "+path+" "+i); for(var pg:c.polygons){ StringBuilder b=new StringBuilder("  Q"); for(var v:pg.vertices()){ Vector3f q=p.pose().transformPosition(v.x()/16f,v.y()/16f,v.z()/16f,new Vector3f()); b.append(" "+q.x*16+","+q.y*16+","+q.z*16+","+v.u()+","+v.v()); } o.println(b); } });
 } o.close(); System.exit(0);} }
