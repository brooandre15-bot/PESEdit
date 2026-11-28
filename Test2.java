import com.fleditor.core.*;
import java.nio.file.*;
import java.util.*;
public class Test2 {
    public static void main(String[] a) throws Exception {
        byte[] fe = Files.readAllBytes(Paths.get(a[0])), before = Files.readAllBytes(Paths.get(a[1])), after = Files.readAllBytes(Paths.get(a[2]));
        EditBin e = EditBin.open(fe); MlBin m = MlBin.open(before);
        TreeMap<Integer,String> cn = e.clubsByCode();
        System.out.println("EDIT clubs by code: " + cn.size());
        Map<Integer,Integer> map = e.idMap();
        int michu=-1, vela=-1;
        for (int i = 0; i < m.playerCount(); i++) { Integer ei = map.get(m.playerId(i)); if (ei==null) continue;
            if (e.name(ei).equals("MICHU")) michu=i; if (e.name(ei).equals("J. VELA")) vela=i; }
        System.out.println("michu="+michu+" club="+m.clubNumber(michu)+" -> "+cn.get(m.clubCode(michu)));
        System.out.println("vela="+vela+" club="+m.clubNumber(vela)+" -> "+cn.get(m.clubCode(vela)));
        int tigres=-1,bolton=-1;
        for (Map.Entry<Integer,Integer> c : m.clubs().entrySet()) { String n = cn.get(c.getValue());
            if ("TIGRES DE LA U.N.A.L".equals(n)) tigres=c.getKey(); if ("BOLTON WANDERERS".equals(n)) bolton=c.getKey(); }
        System.out.println("bolton="+bolton+" tigres="+tigres+" slots="+m.freeNegotiationSlots());
        System.out.println("slot "+m.addNegotiation(michu, bolton, false, 0, 0, 5));
        System.out.println("slot "+m.addNegotiation(vela, tigres, true, 10000000L, 1000000L, 5));
        byte[] out = m.save();
        System.out.println("IDENTICAL to editor output: " + Arrays.equals(out, after));
        if (!Arrays.equals(out, after)) { int d=0; for (int i=0;i<out.length;i++) if (out[i]!=after[i]) d++; System.out.println("diff bytes "+d); }
        for (MlBin.Nego n : MlBin.open(after).negotiations()) System.out.println("neg slot"+n.slot+" player#"+n.player+" dest="+n.destClub+" loan="+n.loan+" fee="+n.fee+" sal="+n.salary+" years="+n.years);
    }
}
