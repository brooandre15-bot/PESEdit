import com.fleditor.core.*;
import java.nio.file.*;
import java.util.*;
public class Test3 {
    public static void main(String[] a) throws Exception {
        byte[] fe = Files.readAllBytes(Paths.get(a[0])), before = Files.readAllBytes(Paths.get(a[1])), after = Files.readAllBytes(Paths.get(a[2]));
        EditBin e = EditBin.open(fe); MlBin m = MlBin.open(before);
        m.addNegotiation(435, 156, false, 0, 0, 5);
        m.addNegotiation(4328, 218, true, 10000000L, 1000000L, 5);
        byte[] out = m.save();
        // compare decrypted plain by re-opening: use save() of reopen of 'after' (roundtrip identical) -> compare plaintext via dump
        java.lang.reflect.Field f = PesFile.class.getDeclaredField("plain"); f.setAccessible(true);
        byte[] p1 = (byte[]) f.get(MlBin.open(out)), p2 = (byte[]) f.get(MlBin.open(after));
        int d=0; for (int i=0;i<p1.length;i++) if (p1[i]!=p2[i]) { if (d<20) System.out.printf("diff @0x%x: %02x vs %02x%n", i-0x308, p1[i]&0xff, p2[i]&0xff); d++; }
        System.out.println("plain diffs: "+d+"  identical encrypted: "+Arrays.equals(out, after));
    }
}
