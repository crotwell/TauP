package edu.sc.seis.TauP.cmdline;

import edu.sc.seis.TauP.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TauP_FindTest {


    @Test
    public void Pn_namedDisconWalk() throws TauModelException {
        TauModel tMod = TauModelLoader.load("iasp91");
        int maxActions = 1;
        TauP_Find find = new TauP_Find();
        // only  moho, cmb, iocb
        find.findExcludeArgs.onlyNamedDiscon = true;
        find.findExcludeArgs.onlyPWave = true;
        find.findExcludeArgs.setExcludeDepthNames(List.of("20", "210", "410", "660", "2889", "5153.9")); // moho 35, iocb 5153.9
        double receiverDepth = 0;
        SeismicPhaseWalk allwalker = find.createWalker(tMod, receiverDepth, find.findExcludeArgs.getExcludedDepths(tMod));
        List<ProtoSeismicPhase> allwalk = allwalker.findEndingPaths(maxActions);

        for (int i = 0; i < allwalk.size()-1; i++) {
            ProtoSeismicPhase proto = allwalk.get(i);
            assertEquals(receiverDepth, proto.endSegment().getEndDepth(), proto.getPuristName());
            for (ProtoSeismicPhase np : allwalk.subList(i+1, allwalk.size())) {
                assertNotEquals(np.getPuristName(), proto.getPuristName(), "Duplicate phase: ");
            }
        }

        List<String> zeroActionNames = List.of("P", "PKp", "PKIkp");
        List<String> oneActionPBounceNames = List.of("Pvmp", "P^mP", "PP",
                "PKpPKp","PKp^mPKp",
                "PKIkpPKIkp", "PKIkp^mPKIkp");
        List<String> diffHeadNames = List.of("Pn", "P35diff" );
        List<String> oneAction = new ArrayList<>();
        oneAction.addAll(zeroActionNames);
        oneAction.addAll(oneActionPBounceNames);
        oneAction.addAll(diffHeadNames);

        for (String phase : oneAction) {
            boolean notFound = true;
            for (ProtoSeismicPhase proto : allwalk) {
                if (proto.getPuristName().equals(phase)) {
                    notFound = false;
                }
            }
            assertFalse(notFound, "allWalk does not contain one action phase: "+phase);
        }
        for (ProtoSeismicPhase proto : allwalk) {
            boolean notFound = true;
            for (String phase : oneAction) {
                if (proto.getPuristName().equals(phase)) {
                    notFound = false;
                }
            }
            assertFalse(notFound, "Found extra, List does not contain phase: "+proto.getPuristName()+"\n"+proto.branchNumSeqStrWithSegBreaks()+"\n"+proto.asSeismicPhase().describe());
        }
        for (int i = 0; i < allwalk.size()-1; i++) {
            for (ProtoSeismicPhase np : allwalk.subList(i+1, allwalk.size())) {
                assertNotEquals(np.getPuristName(), allwalk.get(i).getPuristName(), "Duplicate phase: ");
            }

        }

        assertEquals(oneAction.size(), allwalk.size(), "size of one action walk");
    }

    @Test
    public void namedDisconWalk() throws TauModelException {
        TauModel tMod = TauModelLoader.load("iasp91");
        int maxActions = 1;
        TauP_Find find = new TauP_Find();
        // only  moho, cmb, iocb
        find.findExcludeArgs.onlyNamedDiscon = true;
        find.findExcludeArgs.setExcludeDepthNames(List.of("20", "210", "410", "660")); // moho 35, iocb 5153.9
        double receiverDepth = 0;
        SeismicPhaseWalk allwalker = find.createWalker(tMod, receiverDepth, find.findExcludeArgs.getExcludedDepths(tMod));
        assertTrue(allwalker.isAllowPWave());
        assertTrue(allwalker.isAllowSWave());
        assertTrue(allwalker.isAllowConversions());
        List<ProtoSeismicPhase> allwalk = allwalker.findEndingPaths(maxActions);

        List<String> zeroActionNames = List.of("P", "S", "PKp", "PKIkp");
        List<String> oneActionPBounceNames = List.of("Pvmp", "P^mP", "PP", "Pcp", "PKKp", "PKikp",
                "PKpPKp","PKp^mPKp",
                "PKIIkp", "PKIkKIkp", "PKIkpPKIkp", "PKIkp^mPKIkp");
        List<String> oneActionSBounceNames = List.of("Svms", "S^mS", "SS", "Scs");
        List<String> oneActionConvertNames = List.of("PedmS","Pms", "SedmP", "SedmPKp", "SedmPKIkp",
                "PKpms", "PKIkpms",
                "Smp", "SKp", "SKIkp", "PKs", "PKIks"); // PKJkp has 2
        List<String> diffHeadNames = List.of("Pn", "Sn", "P35diff", "S35diff", "Pdiff", "Sdiff", "PKdiffp", "PKI5154nkp" );
        List<String> oneAction = new ArrayList<>();
        oneAction.addAll(zeroActionNames);
        oneAction.addAll(oneActionPBounceNames);
        oneAction.addAll(oneActionSBounceNames);
        oneAction.addAll(oneActionConvertNames);
        oneAction.addAll(diffHeadNames);

        SeismicNamingLayers seismicNamingLayers = new SeismicNamingLayers(tMod);
        for (ProtoSeismicPhase proto : allwalk) {
            System.err.println(proto.getPuristName()+"    "+proto.branchNumSeqStrWithSegBreaks());
            for (SeismicPhaseSegment seg : proto.getSegmentList()) {
                String start = seismicNamingLayers.legNameForTauBranch(seg.getStartBranch(), seg.getIsPWave(), seg.getLayerPropogationType(), seg.getEndAction());
                String end = seismicNamingLayers.legNameForTauBranch(seg.getEndBranch(), seg.getIsPWave(), seg.getLayerPropogationType(), seg.getEndAction());
                assertEquals(start, end,
                        proto.getPuristName() + " " + proto.branchNumSeqStrWithSegBreaks() + " but " + start + " == " + end);
            }
        }
        for (String phase : oneAction) {
            boolean notFound = true;
            for (ProtoSeismicPhase proto : allwalk) {
                if (proto.getPuristName().equals(phase)) {
                    notFound = false;
                }
            }
            assertFalse(notFound, "allwalk does not contain one action phase: "+phase);
        }
        for (ProtoSeismicPhase proto : allwalk) {
            boolean notFound = true;
            for (String phase : oneAction) {
                if (proto.getPuristName().equals(phase)) {
                    notFound = false;
                }
            }
            assertFalse(notFound, "Found extra, List does not contain phase: "+proto.getPuristName());
        }
        for (int i = 0; i < allwalk.size()-1; i++) {
            for (ProtoSeismicPhase np : allwalk.subList(i+1, allwalk.size())) {
                assertNotEquals(np.getPuristName(), allwalk.get(i).getPuristName(), "Duplicate phase: ");
            }

        }

        assertEquals(oneAction.size(), allwalk.size(), "size of one action walk");
    }

}
