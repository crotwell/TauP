package edu.sc.seis.TauP.cmdline.args;

import edu.sc.seis.TauP.*;
import picocli.CommandLine;

import java.util.ArrayList;
import java.util.List;

public class FindExcludeArgs {


    public List<Double> getExcludedDepths(TauModel tMod) throws TauModelException {
        List<Double> exList = new ArrayList<>(getExcludeDepth(tMod.getVelocityModel()));
        double[] branchDepths = tMod.getBranchDepths();
        for (double branchDepth : branchDepths) {
            if ((onlyNamedDiscon && branchDepth != 0
                    && !tMod.isNoDisconDepth(branchDepth)
                    &&  !tMod.getVelocityModel().isNamedDisconDepth(branchDepth))) {
                exList.add(branchDepth);
            }
        }
        return exList;
    }

    public double excludeDepthTol = 10.0;

    public List<String> getExcludeDepthNames() {
        return excludeDepthNames;
    }

    @CommandLine.Option(names = "--exclude",
            arity = "1..",
            paramLabel = "depth",
            split = ",",
            description = {
                    "Exclude boundaries from phase conversion or reflection interactions",
                    "May be depth (within tol) or named boundary like moho, cmb, iocb"
            })
    public void setExcludeDepthNames(List<String> excludeDepthNames) {
        this.excludeDepthNames = excludeDepthNames;
    }

    List<String> excludeDepthNames = new ArrayList<>();

    List<Double> getExcludeDepth(VelocityModel vMod) throws TauModelException {
        List<Double> excludeDepth = new ArrayList<>();
        for (String discon : excludeDepthNames) {
            if(NamedVelocityDiscon.isMoho(discon)) {
                excludeDepth.add(vMod.getMohoDepth());
                continue;
            } else if(NamedVelocityDiscon.isCmb(discon)) {
                excludeDepth.add(vMod.getCmbDepth());
                continue;
            } else if(NamedVelocityDiscon.isIcocb(discon)) {
                excludeDepth.add(vMod.getIocbDepth());
                continue;
            } else {
                // others like ICE, SEABED, etc
                boolean found = false;
                for (NamedVelocityDiscon nd : vMod.namedDiscon) {
                    if (discon.equals(nd.getName())) {
                        excludeDepth.add(nd.getDepth());
                        found = true;
                        break;
                    }
                }
                if (found) {
                    continue;
                }
            }
            try {
                double d = Double.parseDouble(discon);
                excludeDepth.add(d);
            } catch (NumberFormatException e) {
                throw new TauModelException("Unable to find discontinuity depth for "+discon);
            }
        }
        return excludeDepth;
    }


    public void validateArguments(CommandLine.Model.CommandSpec spec, TauModel tMod) throws TauPException {
        if (onlyPWave && onlySWave) {
            throw new CommandLine.ParameterException(spec.commandLine(),
                    "Only one of --pwaveonly and --swaveonly may be used");
        }
        List<Double> excludeDepths = getExcludedDepths(tMod);
        // throws if cant find depth near discon
        List<Double> actualExcludeDepths = matchDepthToDiscon(excludeDepths, tMod.getVelocityModel(), excludeDepthTol);

    }

    @CommandLine.Option(names = "--onlynameddiscon", description = "only interact with named discontinuities like moho, cmb, iocb")
    public boolean onlyNamedDiscon = false;

    @CommandLine.Option(names = "--pwaveonly", description = "only P wave legs, no S")
    public boolean onlyPWave = false;

    @CommandLine.Option(names = "--swaveonly", description = "only S wave legs, no P")
    public boolean onlySWave = false;


    public List<Double> matchDepthToDiscon(List<Double> excludeDepth, VelocityModel vMod, double tol) throws NoSuchLayerException {
        List<Double> out = new ArrayList<>();
        double[] disconDepths = vMod.getDisconDepths();
        for (Double d : excludeDepth) {
            double best = Double.MAX_VALUE;
            for (double discon : disconDepths) {
                if (Math.abs(d-discon) < Math.abs(d-best) && Math.abs(d-discon) < tol) {
                    best = discon;
                }
            }
            if (best != Double.MAX_VALUE) {
                out.add(best);
            } else {
                String disconList = "";
                for (double v : disconDepths) {
                    disconList += " "+v;
                }
                throw new NoSuchLayerException((vMod.getRadiusOfEarth() -d),
                        "Unable to find discontinuity within "+tol+" km of "+d+" in "+vMod.getModelName()+"\n"
                +"Discons in model: "+disconList);
            }
        }
        return out;
    }
}
