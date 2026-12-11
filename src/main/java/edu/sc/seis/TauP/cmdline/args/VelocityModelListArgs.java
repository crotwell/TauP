package edu.sc.seis.TauP.cmdline.args;

import edu.sc.seis.TauP.*;
import picocli.CommandLine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static edu.sc.seis.TauP.VelocityModel.ND;
import static edu.sc.seis.TauP.VelocityModel.TVEL;
import static edu.sc.seis.TauP.cmdline.args.TableModelArgs.DEFAULT_MODELNAME;

public class VelocityModelListArgs {


    @CommandLine.Option(names={"--mod", "--model"},
            description = "use velocity model \"modelname\" for calculations" +
                    ", format is guessed.",
            paramLabel="model",
            completionCandidates = StdModelGenerator.StdModelCandidates.class
    )
    public void setModelName(List<String> modelFilenames) {
        modelNames = modelFilenames;
    }

    @CommandLine.Option(names = "--nd",
            paramLabel="model",
            description = "\"named discontinuities\" velocity file")
    public void setNDModelFilename(List<String> modelFilenames) {
        ndNames = modelFilenames;
    }

    @CommandLine.Option(names = "--tvel",
            paramLabel="model",
            description = "\".tvel\" velocity file, ala ttimes")
    public void setTvelModelFilename(List<String> modelFilenames) {
        tvelNames = modelFilenames;
    }

    public void addIfNotAlready(VelocityModelArgs vmodArg) {
        for (VelocityModelArgs existingVMod : velocityModelArgsList) {
            if (existingVMod.modelFilename.equals(vmodArg.getModelFilename())) {
                return;
            }
        }
        velocityModelArgsList.add(vmodArg);
    }

    public List<VelocityModel> getVelocityModels() throws VelocityModelException, IOException {
        if (vModList == null) {
            vModList = new ArrayList<>();
            for (VelocityModelArgs vmodArg : getVelocityModelArgsList()) {
                VelocityModel vMod = TauModelLoader.loadVelocityModel(vmodArg.getModelFilename(), vmodArg.getVelFileType());
                if (vMod == null) {
                    throw new VelocityModelException("Velocity model file not found: " + vmodArg.getModelFilename() + ", tried internally and from file");
                }
                vModList.add(vMod);
            }
        }
        return vModList;
    }

    public void clear() {
        vModList.clear();
        velocityModelArgsList.clear();
        modelNames.clear();
        tvelNames.clear();
        ndNames.clear();
    }

    List<String> modelNames = new ArrayList<>();
    List<String> tvelNames = new ArrayList<>();
    List<String> ndNames = new ArrayList<>();


    public int size() {
        return getVelocityModelArgsList().size();
    }

    public List<VelocityModelArgs> getVelocityModelArgsList() {

        for (String modname : modelNames) {
            VelocityModelArgs vmodArg = new VelocityModelArgs();
            vmodArg.setVelFileType(null);
            vmodArg.setModelFilename(modname);
            addIfNotAlready(vmodArg);
        }

        for (String modname : ndNames) {
            VelocityModelArgs vmodArg = new VelocityModelArgs();
            vmodArg.setVelFileType(ND);
            vmodArg.setModelFilename(modname);
            addIfNotAlready(vmodArg);
        }
        for (String modname : tvelNames) {
            VelocityModelArgs vmodArg = new VelocityModelArgs();
            vmodArg.setVelFileType(TVEL);
            vmodArg.setModelFilename(modname);
            addIfNotAlready(vmodArg);
        }
        if (velocityModelArgsList.isEmpty()) {
            // add default, iasp91
            String modelname = TauPConfiguration.getProperty("taup.model.name", DEFAULT_MODELNAME);
            VelocityModelArgs vmodArg = new VelocityModelArgs();
            vmodArg.setVelFileType(null);
            vmodArg.setModelFilename(modelname);
            addIfNotAlready(vmodArg);
        }
        return velocityModelArgsList;
    }



    List<VelocityModelArgs> velocityModelArgsList = new ArrayList<>();


    List<VelocityModel> vModList = null;
}
