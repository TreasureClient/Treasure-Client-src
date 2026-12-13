import java.util.*; import java.lang.reflect.*;
import net.minecraft.core.*; import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.*; import net.minecraft.world.level.block.*; import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*; import net.minecraft.world.phys.shapes.*;
public class Dump {
  static String box(VoxelShape s){ StringBuilder b=new StringBuilder(); for(AABB a:s.toAabbs()) { if(b.length()>0)b.append('|'); b.append(f(a.minX)+" "+f(a.minY)+" "+f(a.minZ)+" "+f(a.maxX)+" "+f(a.maxY)+" "+f(a.maxZ)); } return b.toString(); }
  static String f(double d){ double v=Math.round(d*16*1000)/1000.0; return v==Math.rint(v)?""+(long)v:""+v; }
  public static void main(String[] a) throws Exception {
    net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
    Map<SoundType,String> sn=new HashMap<>(); for(Field f:SoundType.class.getFields()) if(Modifier.isStatic(f.getModifiers())&&f.getType()==SoundType.class) sn.put((SoundType)f.get(null),f.getName());
    var eg=EmptyBlockGetter.INSTANCE; var z=BlockPos.ZERO;
    java.io.PrintStream o=new java.io.PrintStream(a[0],"UTF-8");
    for(Block b:BuiltInRegistries.BLOCK){ String n=BuiltInRegistries.BLOCK.getKey(b).getPath(); var d=b.defaultBlockState();
      o.println("B\t"+n+"\t"+b.getClass().getSimpleName()+"\t"+d.getDestroySpeed(eg,z)+"\t"+b.getExplosionResistance()+"\t"+d.requiresCorrectToolForDrops()+"\t"+sn.get(d.getSoundType())+"\t"+d.getMapColor(eg,z).id+"\t"+b.getFriction()+"\t"+d.hasOffsetFunction()+"\t"+d.getRenderShape()+"\t"+b.getName().getString()+"\t"+d.canBeReplaced()+"\t"+d.isSolid());
      for(BlockState s:b.getStateDefinition().getPossibleStates()){ StringBuilder p=new StringBuilder(); for(var pr:s.getProperties()){ if(p.length()>0)p.append(','); p.append(pr.getName()+"="+nm(s,pr)); }
        String cs,os; try{cs=box(s.getCollisionShape(eg,z));}catch(Throwable t){cs="ERR";} try{os=box(s.getShape(eg,z));}catch(Throwable t){os="ERR";}
        o.println("S\t"+p+"\t"+(s==d?1:0)+"\t"+s.getLightEmission()+"\t"+s.getLightDampening()+"\t"+(s.isSolidRender()?1:0)+"\t"+(s.canOcclude()?1:0)+"\t"+cs+"\t"+os); } }
    var m=net.minecraft.util.datafix.fixes.BlockStateData.class.getDeclaredField("MAP"); m.setAccessible(true); int i=0;
    for(Object x:(Object[])m.get(null)){ if(x!=null) o.println("F\t"+(i>>4)+"\t"+(i&15)+"\t"+((com.mojang.serialization.Dynamic<?>)x).getValue()); i++; }
    o.close(); System.exit(0); }
  static <T extends Comparable<T>> String nm(BlockState s, net.minecraft.world.level.block.state.properties.Property<T> p){ return p.getName(s.getValue(p)); }
}
