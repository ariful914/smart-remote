import static com.example.smartremote.remote.TvWireKt.*;
import java.io.*;
import java.util.*;
class CheckWire {
public static void main(String[] args) {
if(!Arrays.equals(field(10,new byte[]{8,23,16,3}),new byte[]{82,4,8,23,16,3})) throw new AssertionError();
if(!fields(new byte[]{8,2,16,(byte)200,1,(byte)250,1,0}).keySet().equals(Set.of(1,2,31))) throw new AssertionError();
if(frame(new ByteArrayInputStream(new byte[]{2,8,2})).length!=2) throw new AssertionError();
try { frame(new ByteArrayInputStream(new byte[]{2,8})); throw new AssertionError(); } catch(Exception e) { if(!(e instanceof EOFException)) throw e; }
System.out.println("4 checks passed");
}}
