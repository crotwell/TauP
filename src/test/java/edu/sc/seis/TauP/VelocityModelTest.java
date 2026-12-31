package edu.sc.seis.TauP;

import edu.sc.seis.TauP.cmdline.WalkPhaseNamesTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

import static org.junit.jupiter.api.Assertions.*;


public class VelocityModelTest {

    public static String[] modelNames = new String[]{
            "crustless.nd",
            MoonTest.lunarModelFile,
            "cn01.tvel",
            "constant.tvel",
            WalkPhaseNamesTest.marsModelFile
    };

    @BeforeEach
    public void setUp() throws Exception {
    }

    public static VelocityModel loadTestVelMod(String name) throws IOException, VelocityModelException {
        String jarPath = "edu/sc/seis/TauP/" + name;
        InputStream inStream = VelocityModelTest.class.getClassLoader()
                .getResourceAsStream(jarPath);
        assertNotNull(inStream, jarPath);
        BufferedReader in = new BufferedReader(new InputStreamReader(inStream));
        VelocityModel vmod;
        if (name.endsWith(".tvel")) {
            vmod = VelocityModel.readTVelFile(in, name);
        } else {
            vmod = VelocityModel.readNDFile(in, name);
        }
        return vmod;
    }

    @Test
    public void testDisconDepths() throws IOException, VelocityModelException {
        for (String modelName : modelNames) {
            VelocityModel vMod = loadTestVelMod(modelName);
            assertNotEquals(vMod.getMohoDepth(), vMod.getCmbDepth(), modelName + " Moho != CMB");
            if (vMod.getCmbDepth() == vMod.getIocbDepth()) {
                assertEquals(vMod.getRadiusOfEarth(), vMod.getCmbDepth(), 0.00000001, modelName + " cmb=iocb means both at center");
            }
        }
    }

    @Test
    public void testCN01() throws IOException, VelocityModelException {
        String modelName = "cn01.tvel";
        VelocityModel vMod = loadTestVelMod(modelName);

        assertEquals(36, vMod.getMohoDepth(), 0.00000001, "cmb=moho, moho at 36");
        assertEquals(vMod.getRadiusOfEarth(), vMod.getCmbDepth(), 0.00000001, "cmb=moho, cmb at center");
        assertEquals(vMod.getRadiusOfEarth(), vMod.getIocbDepth(), 0.00000001, "cmb=moho, iocb at center");

    }


    @Test
    public void testNoOuterCore() throws IOException, VelocityModelException {
        String modelName = "noOuterCore.nd";
        VelocityModel vMod = loadTestVelMod(modelName);

        assertEquals(35, vMod.getMohoDepth(), 0.00000001, modelName + " moho ");
        assertEquals(2889, vMod.getCmbDepth(), 0.00000001, modelName + "cmb ");
        assertEquals(vMod.getCmbDepth(), vMod.getIocbDepth(), 0.00000001, modelName + "cmb=iocb, iocb ");

    }

    @Test
    public void testNoInnerCore() throws IOException, VelocityModelException {
        String modelName = "noInnerCore.nd";
        VelocityModel vMod = loadTestVelMod(modelName);

        assertEquals(35, vMod.getMohoDepth(), 0.00000001, modelName + " moho ");
        assertEquals(2889, vMod.getCmbDepth(), 0.00000001, modelName + "cmb ");
        assertEquals(vMod.getRadiusOfEarth(), vMod.getIocbDepth(), 0.00000001, modelName + "iocb=center of earth, iocb ");

    }

    @Test
    public void testNDWithoutLabels() throws IOException, VelocityModelException {
        String modelName = "NDNoLabels.nd";
        VelocityModel vMod = loadTestVelMod(modelName);

        assertEquals(36, vMod.getMohoDepth(), 0.00000001, modelName + " moho ");
        assertEquals(2890, vMod.getCmbDepth(), 0.00000001, modelName + "cmb ");
        assertEquals(5154.9, vMod.getIocbDepth(), 0.00000001, modelName + "iocb");

    }

    @Test
    public void testMergeElevatedCrust() throws Exception {
        VelocityModel base = TauModelLoader.loadVelocityModel("ak135", null);
        VelocityLayer[] crust = loadTestVelMod("mycrust.nd").getLayers();
        crust[0].setTopDepth(-0.3);
        VelocityModel merged = base.replaceLayers(crust, "high", false, true);

        assertTrue(merged.validate());
        assertEquals(0, merged.depthAtTop(0));
        assertEquals(15.3, merged.depthAtBottom(0), 1e-8);
        assertEquals(39.3, merged.getMohoDepth(), 1e-8);
        assertEquals(base.getRadiusOfEarth() + 0.3, merged.getRadiusOfEarth(), 1e-8);
        assertEquals(base.getMaxRadius() + 0.3, merged.getMaxRadius(), 1e-8);
        assertEquals(base.getCmbDepth() + 0.3, merged.getCmbDepth(), 1e-8);
        assertEquals(base.getIocbDepth() + 0.3, merged.getIocbDepth(), 1e-8);
        assertEquals(-0.3, crust[0].getTopDepth());
        assertEquals(0, base.depthAtTop(0));
    }

    @Test
    public void testElevatedOverlayEndsInFirstLayer() throws Exception {
        VelocityModel base = TauModelLoader.loadVelocityModel("ak135", null);
        VelocityLayer cap = base.getVelocityLayerClone(0);
        cap.setTopDepth(-1);
        cap.setBotDepth(3);
        VelocityModel merged = base.replaceLayers(new VelocityLayer[]{cap}, "cap", false, false);
        assertTrue(merged.validate());
        assertEquals(4, merged.depthAtBottom(0));
        assertEquals(4, merged.depthAtTop(1));
        assertEquals(base.depthAtBottom(0) + 1, merged.depthAtBottom(1));
    }

    @Test
    public void testMergeMyCrust() throws IOException, VelocityModelException, TauModelException {
        boolean smoothTop = false;
        boolean smoothBot = true;
        String crustModelName = "mycrust.nd";
        VelocityModel crustVMod = loadTestVelMod(crustModelName);
        TauModel tMod = TauModelLoader.load("ak135");
        SlownessModel sMod = tMod.getSlownessModel();
        VelocityModel baseVMod = sMod.getVelocityModel();
        VelocityModel outVMod = baseVMod.replaceLayers(crustVMod.getLayers(), crustModelName, smoothTop, smoothBot);

        assertEquals(39, outVMod.getMohoDepth(), 0.00000001, crustModelName + " moho ");
        assertEquals(baseVMod.getCmbDepth(), outVMod.getCmbDepth(), 0.00000001, crustModelName + " cmb ");
        assertEquals(baseVMod.getIocbDepth(), outVMod.getIocbDepth(), 0.00000001, crustModelName + " iocb ");
    }

    @Test
    public void testElevation() throws IOException, VelocityModelException, TauModelException {
        String crustModelName = "myelevation.nd";
        float elevation = 3000; // 3km
        float elevationKm = elevation/1000;
        TauModel tMod = TauModelLoader.load("ak135");
        SlownessModel sMod = tMod.getSlownessModel();
        VelocityModel baseVMod = sMod.getVelocityModel();
        VelocityModel outVMod = baseVMod.elevationLayer(elevation, crustModelName);

        assertEquals(baseVMod.getNumLayers() + 1, outVMod.getNumLayers());
        assertEquals(baseVMod.getMohoDepth() + elevationKm, outVMod.getMohoDepth(), 0.00000001, crustModelName + " moho ");
        assertEquals(baseVMod.getCmbDepth() + elevationKm, outVMod.getCmbDepth(), 0.00000001, crustModelName + " cmb ");
        assertEquals(baseVMod.getIocbDepth() + elevationKm, outVMod.getIocbDepth(), 0.00000001, crustModelName + " iocb ");
        assertEquals(baseVMod.getRadiusOfEarth() + elevationKm, outVMod.getRadiusOfEarth(), 0.00000001, crustModelName + " radius ");
    }

    @Test
    public void testChopOceanElevation() throws IOException, VelocityModelException, TauModelException {
        String crustModelName = "myelevation.nd";
        float elevation = -3000; // negative 1km, chop off the ocean
        float elevationKm = elevation/1000;
        TauModel tMod = TauModelLoader.load("ak135favg");
        SlownessModel sMod = tMod.getSlownessModel();
        VelocityModel baseVMod = sMod.getVelocityModel();
        VelocityModel outVMod = baseVMod.elevationLayer(elevation, crustModelName);

        assertEquals(baseVMod.getNumLayers()-1 , outVMod.getNumLayers()); // same num layers
        assertEquals(baseVMod.getMohoDepth() + elevationKm, outVMod.getMohoDepth(), 0.00000001, crustModelName + " moho ");
        assertEquals(baseVMod.getCmbDepth() + elevationKm, outVMod.getCmbDepth(), 0.00000001, crustModelName + " cmb ");
        assertEquals(baseVMod.getIocbDepth() + elevationKm, outVMod.getIocbDepth(), 0.00000001, crustModelName + " iocb ");
        assertEquals(baseVMod.getRadiusOfEarth() + elevationKm, outVMod.getRadiusOfEarth(), 0.00000001, crustModelName + " radius ");
    }

    @Test
    public void testNegativeElevation() throws IOException, VelocityModelException, TauModelException {
        String crustModelName = "myelevation.nd";
        float elevation = -20000; // negative 20km, chop off top crust layer and part of lower crust of PREM
        float elevationKm = elevation/1000;
        TauModel tMod = TauModelLoader.load("prem");
        SlownessModel sMod = tMod.getSlownessModel();
        VelocityModel baseVMod = sMod.getVelocityModel();
        VelocityModel outVMod = baseVMod.elevationLayer(elevation, crustModelName);

        assertEquals(baseVMod.getNumLayers()-1 , outVMod.getNumLayers()); // same num layers
        assertEquals(4.4, outVMod.getMohoDepth(), 0.00000001, crustModelName + " moho ");
        assertEquals(baseVMod.getMohoDepth() + elevationKm, outVMod.getMohoDepth(), 0.00000001, crustModelName + " moho ");
        assertEquals(baseVMod.getCmbDepth() + elevationKm, outVMod.getCmbDepth(), 0.00000001, crustModelName + " cmb ");
        assertEquals(baseVMod.getIocbDepth() + elevationKm, outVMod.getIocbDepth(), 0.00000001, crustModelName + " iocb ");
        assertEquals(baseVMod.getRadiusOfEarth() + elevationKm, outVMod.getRadiusOfEarth(), 0.00000001, crustModelName + " radius ");
    }

    @Test
    public void testNamedDiscon() throws IOException, VelocityModelException, TauModelException {
        TauModel tMod = TauModelLoader.load("iasp91");
        VelocityModel vMod = tMod.getVelocityModel();
        assertEquals(35, vMod.getMohoDepth());
        assertTrue(vMod.isNamedDisconDepth(35));
        assertEquals(2889, vMod.getCmbDepth());
        assertTrue(vMod.isNamedDisconDepth(2889));
        assertEquals(5153.9, vMod.getIocbDepth());
        assertTrue(vMod.isNamedDisconDepth(5153.9));
    }
}
