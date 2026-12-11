package edu.sc.seis.TauP.cmdline;

import com.google.gson.GsonBuilder;
import edu.sc.seis.TauP.*;
import edu.sc.seis.TauP.cmdline.args.*;
import edu.sc.seis.TauP.gson.GsonUtil;
import picocli.CommandLine;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

import static edu.sc.seis.TauP.XYPlottingData.trimAllToMinMax;
import static edu.sc.seis.TauP.cmdline.TauP_Tool.ABREV_SYNOPSIS;
import static edu.sc.seis.TauP.cmdline.TauP_Tool.OPTIONS_HEADING;

@CommandLine.Command(name = "refltrans",
        description = "Plot reflection and transmission coefficients for a discontinuity.",
        defaultValueProvider = TauPConfiguration.class,
        optionListHeading = OPTIONS_HEADING,
        abbreviateSynopsis = ABREV_SYNOPSIS,
        usageHelpAutoWidth = true)
public class TauP_ReflTransPlot extends  TauP_Tool {

    public static final String DEFAULT_OUTFILE = "taup_refltrans";

    public TauP_ReflTransPlot() {
        super(new GraphicOutputTypeArgs(OutputTypes.TEXT, "taup_refltrans"));
        outputTypeArgs = (GraphicOutputTypeArgs)abstractOutputTypeArgs;
        outputTypeArgs.setOutFileBase(DEFAULT_OUTFILE);
    }

    @Override
    public void init() throws TauPException {

    }

    @Override
    public void start() throws IOException, TauPException {
        double step;
        if (isLinearRayParam()) {
            step = rayparamStep;
        } else {
            step = angleStep;
        }
        List<XYPlottingData> xypList;

        VelocityModel vMod = null;
        if (velocityDiscontinuity == null) {
            vMod = TauModelLoader.loadVelocityModel(modelArgs.getModelName(), modelType);
            if (vMod == null) {
                throw new TauPException("Unable to find model " + modelArgs.getModelName());
            }
        }
        if (fsrf) {
            // special case for free surface as which is above/below can be confusing, fix by using the non-zero layer
            yAxisType.addAll(ReflTransAxisType.allFreeRF);
            if (velocityDiscontinuity == null) {
                xypList = calculateFSRF(vMod, inpwave, inswave, inshwave, isLinearRayParam(), step);
            } else {
                modelArgs.setModelName(velocityDiscontinuity.asName());
                if (velocityDiscontinuity.getInVp() == 0 && velocityDiscontinuity.getTrVp() != 0) {
                    // use lower layer
                    xypList = calculateFSRF(velocityDiscontinuity.getTrVp(), velocityDiscontinuity.getTrVs(), velocityDiscontinuity.getTrRho(),
                            inpwave, inswave, inshwave, isLinearRayParam(), step);
                } else if (velocityDiscontinuity.getTrVp() == 0 && velocityDiscontinuity.getInVp() != 0) {
                    xypList = calculateFSRF(velocityDiscontinuity.getInVp(), velocityDiscontinuity.getInVs(), velocityDiscontinuity.getInRho(),
                            inpwave, inswave, inshwave, isLinearRayParam(), step);
                } else {
                    throw new TauPException("Both above and below Vp are zero, cannot calculate free surface receiver function");
                }
            }
        } else {
            if (isAngles() ) {
                yAxisType.addAll(ReflTransAxisType.allAngle);
            } else if (isEnergyFlux()) {
                yAxisType.addAll(ReflTransAxisType.allEnergy);
            } else if (isPhase()) {
                yAxisType.addAll(ReflTransAxisType.allPhase);
            } else if (isDisplacement() || yAxisType.isEmpty()) {
                yAxisType.addAll(ReflTransAxisType.allDisplacement);
            }
            if (velocityDiscontinuity == null) {
                xypList = calculate(vMod, getDepth(), isIncidentDown(), inpwave, inswave, inshwave, isLinearRayParam(), step);
            } else {
                xypList = calculate(
                        velocityDiscontinuity.getInVp(), velocityDiscontinuity.getInVs(), velocityDiscontinuity.getInRho(),
                        velocityDiscontinuity.getTrVp(), velocityDiscontinuity.getTrVs(), velocityDiscontinuity.getTrRho(),
                        isIncidentDown(), inpwave, inswave, inshwave, isLinearRayParam(), step);
                modelArgs.setModelName(velocityDiscontinuity.asName());
            }
        }
        if (xAxisMinMax.length == 2 || yAxisMinMax.length == 2) {
            xypList = trimAllToMinMax(xypList, xAxisMinMax, yAxisMinMax);
        }
        PrintWriter writer = outputTypeArgs.createWriter(spec.commandLine().getOut());
        printResult(writer, xypList);
        writer.close();
    }


    public void printResult(PrintWriter writer, List<XYPlottingData> xyPlots) throws TauPException {
        XYPlotOutput xyOut = new XYPlotOutput(xyPlots);
        xyOut.setxAxisMinMax(xAxisMinMax);
        xyOut.setyAxisMinMax(yAxisMinMax);
        xyOut.setColoringArgs(coloring);
        xyOut.getColoringArgs().setColoring(ColorType.phase);
        String title = "";
        if (velocityDiscontinuity != null) {
            title = velocityDiscontinuity.asName();
        } else {
            title = modelArgs.getModelName() +" at ";
            if (fsrf || depth == 0 || NamedVelocityDiscon.SURFACE.equalsIgnoreCase(depthName)) {
                title += " surface";
            } else {
                if (depthName != null ) {
                    title += depthName;
                } else {
                    title += depth + " km";
                }
            }
        }
        if ( fsrf || ! isIncidentDown()) {
            title += ", inc. up";
        } else {
            title += ", inc. down";
        }
        xyOut.setTitle(title);
        String yAxisActual = "";
        boolean hasDisplacement = false;
        boolean hasAngle = false;
        boolean hasEnergy = false;
        boolean hasPhase = false;
        boolean hasFreeSurface = false;
        for (XYPlottingData xyp : xyPlots) {
            try {
                ReflTransAxisType axisType = ReflTransAxisType.valueOf(xyp.yAxisType);
                if (ReflTransAxisType.allDisplacement.contains(axisType)) {
                    hasDisplacement = true;
                } else if (ReflTransAxisType.allAngle.contains(axisType)) {
                    hasAngle = true;
                } else if (ReflTransAxisType.allEnergy.contains(axisType)) {
                    hasEnergy = true;
                } else if (ReflTransAxisType.allPhase.contains(axisType)) {
                    hasPhase = true;
                } else if (ReflTransAxisType.allFreeRF.contains(axisType)) {
                    hasFreeSurface = true;
                } else {
                    yAxisActual += xyp.label + ",";
                }
            } catch (IllegalArgumentException e) {
                Alert.warning("Unknown ReflTransAxisType: '"+xyp.yAxisType+"'");
                yAxisActual += xyp.label + ",";
            }
        }
        if (hasDisplacement) {
            yAxisActual += " Displacement,";
        }
        if (hasAngle) {
            yAxisActual += " Angle,";
        }
        if (hasEnergy) {
            yAxisActual += " Energy,";
        }
        if (hasPhase) {
            yAxisActual += " Phase,";
        }
        if (hasFreeSurface) {
            yAxisActual += " Free Surface RF,";
        }
        if (yAxisActual.length()>0 ) {
            yAxisActual = yAxisActual.substring(0, yAxisActual.length() - 1) + " Coeff.";
        }
        xyOut.setXLabel(DegRayParam.labelFor(xAxisType));
        xyOut.setYLabel(yAxisActual);
        if (getOutputFormat().equalsIgnoreCase(OutputTypes.JSON)) {
            ReflTransResult rtResult;
            VelocityDiscontinuity lp;
            if (velocityDiscontinuity != null) {
                lp = velocityDiscontinuity;
                if (!isIncidentDown()) {
                    lp = lp.flip();
                }
            } else {
                if (fsrf) {
                    lp = VelocityDiscontinuity.freeSurface(modelArgs.getTauModel().getVelocityModel());
                } else {
                    lp = VelocityDiscontinuity.fromVelocityModel(modelArgs.getTauModel().getVelocityModel(), depth, isIncidentDown());
                }
            }
            rtResult = new ReflTransResult(lp, xyOut);
            rtResult.setDepth(depth);
            rtResult.setDepthName(depthName);
            rtResult.setFsrf(fsrf);
            rtResult.setDowngoing(isIncidentDown()&&!fsrf); // free surface always up
            boolean doAll =  (!inpwave && ! inswave && ! inshwave);
            rtResult.setInpwave(inpwave || doAll);
            rtResult.setInswave(inswave || doAll);
            rtResult.setInshwave(inshwave || doAll);
            GsonBuilder gsonBuilder = GsonUtil.createGsonBuilder();
            writer.println(gsonBuilder.create().toJson(rtResult));
            writer.flush();
        } else if (getOutputFormat().equalsIgnoreCase(OutputTypes.GMT)) {
            xyOut.printAsGmtScript(writer, toolNameFromClass(this.getClass()), getCmdLineArgs(), outputTypeArgs, legendArgs);
        } else if (getOutputFormat().equalsIgnoreCase(OutputTypes.TEXT) ) {
            xyOut.printAsGmtText(writer);
        } else if (getOutputFormat().equalsIgnoreCase(OutputTypes.HTML)) {
            xyOut.printAsHtml(writer, toolNameFromClass(this.getClass()), getCmdLineArgs(),
                    outputTypeArgs.getPixelWidth(),
                    SvgUtil.createReflTransCSSColors()+"\n", legendArgs);
        } else if (getOutputFormat().equalsIgnoreCase(OutputTypes.SVG)) {
            //String xLabel = ReflTransAxisType.labelFor(xAxisType);
            xyOut.printAsSvg(writer, toolNameFromClass(this.getClass()), getCmdLineArgs(),
                    outputTypeArgs.getPixelWidth(),
                    SvgUtil.createReflTransCSSColors()+"\n", legendArgs);
        } else {
            throw new IllegalArgumentException("Unknown output format: " + getOutputFormat());
        }
        writer.flush();
    }

    @Override
    public void destroy() throws TauPException {

    }

    @Override
    public void validateArguments() throws TauPException {
        if (velocityDiscontinuity == null && (depth == -1 && depthName == null) && ! fsrf) {
            throw new TauPException(
                    "Either --layer, or --mod and --depth must be given to specify layer parameters");
        }
        if (fsrf && depth > 0.0) {
            throw new CommandLine.ParameterException(spec.commandLine(), "depth must be zero for free surface receiver function, --fsfr");
        }
    }


    public List<XYPlottingData> calculateFSRF(
            double pVel, double sVel, double rho,
            boolean inpwave,
            boolean inswave,
            boolean inshwave,
            boolean linearRayParam,
            double angleStep) throws VelocityModelException {
        ReflTrans reflTranCoef = VelocityModel.calcReflTransCoef(0, 0, 0,
                pVel, sVel, rho, false);
        if (sVel == 0.0) {
            // ocean at free surface
            yAxisType = List.of(ReflTransAxisType.FreeRecFuncPr,
                    ReflTransAxisType.FreeRecFuncPz);
        } else {
            yAxisType = List.of(ReflTransAxisType.FreeRecFuncPr, ReflTransAxisType.FreeRecFuncSvr,
                    ReflTransAxisType.FreeRecFuncPz, ReflTransAxisType.FreeRecFuncSvz, ReflTransAxisType.FreeRecFuncSh);

        }
        return calculate(reflTranCoef, inpwave, inswave, inshwave, linearRayParam, angleStep);
    }

    public List<XYPlottingData> calculateFSRF(
            VelocityModel vMod,
            boolean inpwave,
            boolean inswave,
            boolean inshwave,
            boolean linearRayParam,
            double angleStep) throws VelocityModelException {
        double depth = 0.0;
        if (!vMod.isDisconDepth(depth)) {
            throw new CommandLine.ParameterException(spec.commandLine(), "Depth is not a discontinuity in " + vMod.getModelName() + ": " + depth);
        }
        ReflTrans reflTranCoef = vMod.calcReflTransCoefFreeSurface();

        if (vMod.getVelocityLayer(0).getTopSVelocity() == 0.0) {
            // ocean at free surface
            yAxisType = List.of(ReflTransAxisType.FreeRecFuncPr,
                    ReflTransAxisType.FreeRecFuncPz);
        } else {
            yAxisType = List.of(ReflTransAxisType.FreeRecFuncPr, ReflTransAxisType.FreeRecFuncSvr,
                    ReflTransAxisType.FreeRecFuncPz, ReflTransAxisType.FreeRecFuncSvz, ReflTransAxisType.FreeRecFuncSh);

        }
        return calculate(reflTranCoef, inpwave, inswave, inshwave, linearRayParam, angleStep);
    }

    public List<XYPlottingData> calculate(
                         VelocityModel vMod,
                         double depth,
                         boolean downgoing,
                         boolean inpwave,
                         boolean inswave,
                         boolean inshwave,
                         boolean linearRayParam,
                         double angleStep) throws VelocityModelException {
        if (!vMod.isDisconDepth(depth)) {
            throw new CommandLine.ParameterException(spec.commandLine(), "Depth is not a discontinuity in " + vMod.getModelName() + ": " + depth);
        }
        ReflTrans reflTranCoef = vMod.calcReflTransCoef(depth, downgoing);

        return calculate(reflTranCoef, inpwave, inswave, inshwave, linearRayParam, angleStep);
    }

    public List<XYPlottingData> calculate(double topVp, double topVs, double topDensity,
                         double botVp, double botVs, double botDensity,
                         boolean downgoing,
                         boolean inpwave, boolean inswave, boolean inshwave,
                         boolean linearRayParam,
                         double angleStep) throws VelocityModelException {
        ReflTrans reflTranCoef = VelocityModel.calcReflTransCoef(
                topVp, topVs, topDensity,
                botVp, botVs, botDensity, downgoing);
        return calculate(reflTranCoef, inpwave, inswave, inshwave, linearRayParam, angleStep);
    }


    public String createTitle(ReflTrans reflTransCoef, boolean inpwave, boolean inswave) {
        String title;
        if (reflTransCoef.getBotVp() == 0) {
            title = "Free surface: "+ reflTransCoef.getTopVp() +","+ reflTransCoef.getTopVs() +","+ reflTransCoef.getTopDensity() +" ";
        } else {
            if (reflTransCoef.getTopVs() == 0) {
                title = "In Fluid: " + reflTransCoef.getTopVp() + "," + reflTransCoef.getTopVs() + "," + reflTransCoef.getTopDensity() + " ";
            } else {
                title = "In Solid: " + reflTransCoef.getTopVp() + "," + reflTransCoef.getTopVs() + "," + reflTransCoef.getTopDensity() + " ";
            }
            if (reflTransCoef.getBotVs() == 0) {
                title += "to Fluid: " + reflTransCoef.getBotVp() + "," + reflTransCoef.getBotVs() + "," + reflTransCoef.getBotDensity() + ": ";
            } else {
                title += "to Solid: "  + reflTransCoef.getBotVp() + "," + reflTransCoef.getBotVs() + "," + reflTransCoef.getBotDensity() + ": ";
            }
        }
        title += inpwave ? ("P at "+ reflTransCoef.getTopVp() +" ") : "";
        title += inswave ? ("S at "+ reflTransCoef.getTopVs() +" ") : "";
        return title;
    }

    public List<XYPlottingData> calculate(ReflTrans reflTranCoef,
                         boolean inpwave,
                         boolean inswave,
                         boolean inshwave,
                         boolean linearRayParam,
                         double step) throws VelocityModelException {
        List<XYPlottingData> out = new ArrayList<>();
        double minX = 0.0f;
        double maxX = 90.0f;
        if (linearRayParam) {
            // max rp always S if using, but check for 0.0 from fluid
            maxX = 1.0 / (((inswave || inshwave) && reflTranCoef.getTopVs()!=0.0) ? reflTranCoef.getTopVs() : reflTranCoef.getTopVp());

        }
        // slightly smaller as horizontal ray has error in Rpp calc, sign reversal
        float maxXPercent = 0.999999f;
        maxX = maxX * maxXPercent;

        boolean doAll =  (!inpwave && ! inswave && ! inshwave);

        if (yAxisType.isEmpty()) {
            yAxisType = ReflTransAxisType.allDisplacement;
        }
        if (inpwave || doAll) {
            double invel = reflTranCoef.getTopVp();
            // to calc flat earth ray param from incident angle
            double oneOverV = 1.0 / invel;
            double maxX_inP = maxX;
            if (linearRayParam) {
                // max rp always S if using
                maxX_inP = 1.0 / reflTranCoef.getTopVp() * maxXPercent;
            }
            if (yAxisType.contains(ReflTransAxisType.Rpp)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Rpp,
                        reflTranCoef::getRpp
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RppEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RppEnergy,
                        reflTranCoef::getEnergyFluxRpp
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RppPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RppPhase,
                        reflTranCoef::getRppPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RppReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RppReal,
                        reflTranCoef::getRppReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RppImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RppImag,
                        reflTranCoef::getRppImag
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.Tpp)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Tpp,
                        reflTranCoef::getTpp
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TppEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TppEnergy,
                        reflTranCoef::getEnergyFluxTpp
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TppPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TppPhase,
                        reflTranCoef::getTppPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TppReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TppReal,
                        reflTranCoef::getTppReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TppImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TppImag,
                        reflTranCoef::getTppImag
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.Rps)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Rps,
                        reflTranCoef::getRps
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.RpsEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RpsEnergy,
                        reflTranCoef::getEnergyFluxRps
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.RpsPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RpsPhase,
                        reflTranCoef::getRpsPhase
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.RpsReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RpsReal,
                        reflTranCoef::getRpsReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RpsImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RpsImag,
                        reflTranCoef::getRpsImag
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.Tps)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Tps,
                        reflTranCoef::getTps
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TpsEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TpsEnergy,
                        reflTranCoef::getEnergyFluxTps
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TpsPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TpsPhase,
                        reflTranCoef::getTpsPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TpsReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TpsReal,
                        reflTranCoef::getTpsReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TpsImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TpsImag,
                        reflTranCoef::getTpsImag
                );
                out.add(xyp);
            }

            // angle calculations

            if (yAxisType.contains(ReflTransAxisType.RpAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RpAngle,
                        reflTranCoef::getAngleR_p
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.RsAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RsAngle,
                        reflTranCoef::getAngleR_s
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TpAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX_inP, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TpAngle,
                        reflTranCoef::getAngleT_p
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TsAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TsAngle,
                        reflTranCoef::getAngleT_s
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.FreeRecFuncPz)) {
                CalcReflTranFunction<Double, Double> calcFn=null;
                if (reflTranCoef instanceof ReflTransSolidFreeSurface) {
                    ReflTransSolidFreeSurface rtfree = (ReflTransSolidFreeSurface)reflTranCoef;
                    calcFn = rtfree::getFreeSurfaceReceiverFunP_z;
                } else if (reflTranCoef instanceof ReflTransFluidFreeSurface) {
                    ReflTransFluidFreeSurface rtfree = (ReflTransFluidFreeSurface)reflTranCoef;
                    calcFn = rtfree::getFreeSurfaceReceiverFunP_z;
                } else {
                    throw new VelocityModelException("ReflTran not for free surface: "+(reflTranCoef.getClass().getName()));
                }

                XYPlottingData xyp_z = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.FreeRecFuncPz,
                        calcFn
                );
                out.add(xyp_z);
            }
            if (yAxisType.contains(ReflTransAxisType.FreeRecFuncPr)) {
                if (! (reflTranCoef instanceof ReflTransFreeSurface)) {
                    throw new VelocityModelException("ReflTran not for free surface: "+(reflTranCoef.getClass().getName()));
                }
                ReflTransFreeSurface rtfree = (ReflTransFreeSurface)reflTranCoef;
                XYPlottingData xyp_r = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.FreeRecFuncPr,
                        rtfree::getFreeSurfaceReceiverFunP_r
                );
                out.add(xyp_r);
            }
        }
        if (inswave || doAll) {
            // in swave,
            double invel = reflTranCoef.getTopVs();
            // to calc flat earth ray param from incident angle
            double oneOverV = 1.0 / invel;

            if (yAxisType.contains(ReflTransAxisType.Rsp)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Rsp,
                        reflTranCoef::getRsp
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RspEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RspEnergy,
                        reflTranCoef::getEnergyFluxRsp
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RspPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RspPhase,
                        reflTranCoef::getRspPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RspReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RspReal,
                        reflTranCoef::getRspReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RspImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RspImag,
                        reflTranCoef::getRspImag
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.Tsp)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Tsp,
                        reflTranCoef::getTsp
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TspEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TspEnergy,
                        reflTranCoef::getEnergyFluxTsp
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TspPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TspPhase,
                        reflTranCoef::getTspPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TspReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TspReal,
                        reflTranCoef::getTspReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TspImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TspImag,
                        reflTranCoef::getTspImag
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.Rss)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Rss,
                        reflTranCoef::getRss
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RssEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RssEnergy,
                        reflTranCoef::getEnergyFluxRss
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RssPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RssPhase,
                        reflTranCoef::getRssPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RssReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RssReal,
                        reflTranCoef::getRssReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RssImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RssImag,
                        reflTranCoef::getRssImag
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.Tss)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Tss,
                        reflTranCoef::getTss
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TssEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TssEnergy,
                        reflTranCoef::getEnergyFluxTss
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TssPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TssPhase,
                        reflTranCoef::getTssPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TssReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TssReal,
                        reflTranCoef::getTssReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TssImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TssImag,
                        reflTranCoef::getTssImag
                );
                out.add(xyp);
            }


            if (yAxisType.contains(ReflTransAxisType.RpAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RpAngle,
                        reflTranCoef::getAngleR_p
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.RsAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RsAngle,
                        reflTranCoef::getAngleR_s
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TpAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TpAngle,
                        reflTranCoef::getAngleT_p
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.TsAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TsAngle,
                        reflTranCoef::getAngleT_s
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.FreeRecFuncSvz)) {
                if (! (reflTranCoef instanceof ReflTransFreeSurface)) {
                    throw new VelocityModelException("ReflTran not for free surface: "+(reflTranCoef.getClass().getName()));
                }
                ReflTransFreeSurface rtfree = (ReflTransFreeSurface)reflTranCoef;
                XYPlottingData xyp_z = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.FreeRecFuncSvz,
                        rtfree::getFreeSurfaceReceiverFunSv_z
                );
                out.add(xyp_z);
            }
            if (yAxisType.contains(ReflTransAxisType.FreeRecFuncSvr)) {
                if (! (reflTranCoef instanceof ReflTransFreeSurface)) {
                    throw new VelocityModelException("ReflTran not for free surface: "+(reflTranCoef.getClass().getName()));
                }
                ReflTransFreeSurface rtfree = (ReflTransFreeSurface)reflTranCoef;
                XYPlottingData xyp_r = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.FreeRecFuncSvr,
                        rtfree::getFreeSurfaceReceiverFunSv_r
                );
                out.add(xyp_r);
            }
        }
        if (inshwave || doAll) {
            double invel = reflTranCoef.getTopVs();
            // to calc flat earth ray param from incident angle
            double oneOverV = 1.0 / invel;

            if (yAxisType.contains(ReflTransAxisType.Rshsh)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Rshsh,
                        reflTranCoef::getRshsh
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RshshEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RshshEnergy,
                        reflTranCoef::getEnergyFluxRshsh
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RshshPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RshshPhase,
                        reflTranCoef::getRshshPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RshshReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RshshReal,
                        reflTranCoef::getRshshReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.RshshImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RshshImag,
                        reflTranCoef::getRshshImag
                );
                out.add(xyp);
            }

            if (yAxisType.contains(ReflTransAxisType.Tshsh)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.Tshsh,
                        reflTranCoef::getTshsh
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TshshEnergy)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TshshEnergy,
                        reflTranCoef::getEnergyFluxTshsh
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TshshPhase)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TshshPhase,
                        reflTranCoef::getTshshPhase
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TshshReal)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TshshReal,
                        reflTranCoef::getTshshReal
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.TshshImag)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TshshImag,
                        reflTranCoef::getTshshImag
                );
                out.add(xyp);
            }


            if (yAxisType.contains(ReflTransAxisType.RsAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.RsAngle,
                        reflTranCoef::getAngleR_s
                );
                out.add(xyp);
            }


            if (yAxisType.contains(ReflTransAxisType.TsAngle)) {
                XYPlottingData xyp = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.TsAngle,
                        reflTranCoef::getAngleT_s
                );
                out.add(xyp);
            }
            if (yAxisType.contains(ReflTransAxisType.FreeRecFuncSh) && reflTranCoef instanceof ReflTransSolidFreeSurface) {
                ReflTransSolidFreeSurface rtfree = (ReflTransSolidFreeSurface)reflTranCoef;
                XYPlottingData xyp_z = calculateForType(reflTranCoef, minX, maxX, step, linearRayParam, oneOverV,
                        ReflTransAxisType.FreeRecFuncSh,
                        rtfree::getFreeSurfaceReceiverFunSh
                );
                out.add(xyp_z);
            }
        }



        return out;
    }

    protected XYPlottingData calculateForType(ReflTrans reflTranCoef,
                               double minX, double maxX, double step,
                               boolean linearRayParam, double oneOverV,
                               ReflTransAxisType label,
                               CalcReflTranFunction<Double, Double> calcFn) throws VelocityModelException {
        List<XYSegment> segments = new ArrayList<>();
        String xAxisType = linearRayParam ? DegRayParam.rayparam.name() : DegRayParam.degree.name();
        List<String> cssClassList = new ArrayList<>();
        cssClassList.add(label.name());
        XYPlottingData xyp = new XYPlottingData(segments, xAxisType, label.name(), ReflTransAxisType.labelFor(label), cssClassList);
        try {
            // side effect, check type is allowed, ie may be S in fluid
            calcFn.apply(0.0);
        } catch (VelocityModelException e) {
            // illegal refltrans type for this coef, ie Tss for solid-fluid
            // just skip
            if (isDEBUG()) {
                Alert.warning("Skip as type not allowed: "+calcFn);
            }
            return xyp;
        }
        List<Double> xList = new ArrayList<>();
        List<Double> yList = new ArrayList<>();

        double i;
        double[] critSlownesses = reflTranCoef.calcCriticalRayParams();
        for (i = minX; i <= maxX; i += step) {
            double rayParam;
            double nextrayParam;
            if (linearRayParam) {
                rayParam = i;
                nextrayParam = rayParam+step;
            } else {
                rayParam = oneOverV * Math.sin(i * SphericalCoords.DtoR);
                nextrayParam = oneOverV * Math.sin((i+step) * SphericalCoords.DtoR);
            }
            double val = calcFn.apply(rayParam);
            if (isAbsolute()) {
                val = Math.abs(val);
            }
            xList.add(i);
            yList.add(val);
            for (double critSlowness : critSlownesses) {
                if ( rayParam < critSlowness && nextrayParam > critSlowness) {
                    double xval = linearRayParam ? critSlowness : Math.asin(critSlowness / oneOverV) * SphericalCoords.RtoD;
                    if (xval < maxX) {
                        // maxX may be crit slowness, but handle adding it below, and should not add if xval > maxX
                        val = calcFn.apply(critSlowness);
                        if (isAbsolute()) {
                            val = Math.abs(val);
                        }
                        xList.add(xval);
                        yList.add(val);
                    }
                }
            }
        }
        if ( i < maxX+step ) {
            // perhaps step was not even divide (max-min) when just one S,P, so add last value
            // but step back from end a touch as equation doesn't make sense at horizontal, and can get odd result
            double rayParam;
            if (linearRayParam) {
                rayParam = maxX;
            } else {
                rayParam = oneOverV * Math.sin(maxX * SphericalCoords.DtoR);
            }
            double val = calcFn.apply(rayParam);
            if (isAbsolute()) {
                val = Math.abs(val);
            }
            xList.add(maxX);
            yList.add(val);
        }
        XYSegment seg = XYSegment.fromSingleList(xList, yList);
        segments.add(seg);
        return xyp;
    }

    public double getDepth() throws TauModelException {
        if (depthName != null ) {
            VelocityModel vMod = getModelArgs().getTauModel().getVelocityModel();
            for (NamedVelocityDiscon nd : vMod.getNamedDiscons()) {
                if (depthName.equalsIgnoreCase(nd.getPreferredName()) || depthName.equalsIgnoreCase(nd.getName())) {
                    return nd.getDepth();
                }
            }
            throw new TauModelException("Depth named '"+depthName+"' not known in "+vMod.getModelName());
        }
        return depth;
    }

    @CommandLine.Option(names = "--depth",
            description = "Depth in model to get boundary parameters, may be number or name like moho.")
    public void setDepth(String depthOrName) {
        try {
            double d = Double.parseDouble(depthOrName);
            setDepth(d);
        } catch (NumberFormatException e ) {
            // try to find by name later?
            depthName = depthOrName;
        }
    }

    public void setDepth(double depth) {
        this.depth = depth;
    }

    public void setLayerParams(double topVp, double topVs, double topDensity,
                               double botVp, double botVs, double botDensity) {
        velocityDiscontinuity = new VelocityDiscontinuity(topVp, topVs, topDensity, botVp, botVs, botDensity);
    }

    @CommandLine.Mixin
    GraphicOutputTypeArgs outputTypeArgs;

    @Override
    public String getOutputFormat() {
        return outputTypeArgs.getOutputFormat();
    }

    @CommandLine.Option(names = "--down",
            description = "incident is downgoing"
    )
    public void setIncidentDown(boolean indown) {
        this.indown = indown;
    }
    @CommandLine.Option(names = "--up",
            defaultValue = "false",
            description = "incident is upgoing, reverses the sense of the boundary"
    )
    public void setIncidentUp(boolean inup) {
        this.indown = ! inup;
    }

    public boolean isIncidentDown() {
        if (indown == null) {
            return true;
        }
        return indown;
    }

    @CommandLine.Option(names = "--pwave", description = "incident P wave")
    public void setIncidentPWave(boolean inpwave) {
        this.inpwave = inpwave;
    }
    public boolean isIncidentPWave() { return inpwave;}

    @CommandLine.Option(names = "--swave", description = "incident S wave")
    public void setIncidentSWave(boolean inswave) {
        this.inswave = inswave;
    }
    public boolean isIncidentSWave() { return inswave;}
    @CommandLine.Option(names = "--shwave", description = "incident SH wave")
    public void setIncidentShWave(boolean inshwave) {
        this.inshwave = inshwave;
    }
    public boolean isIncidentShWave() { return inshwave;}

    @CommandLine.Option(names = "--energyflux",
            description = "all energy flux coefficients, like TppEnergy")
    public void setEnergyFlux(boolean energyFlux) {
        this.energyflux = energyFlux;
    }
    public boolean isEnergyFlux() { return energyflux;}

    @CommandLine.Option(names = "--displacement",
            description = "all displacement amplitude coefficients, like Tpp")
    public void setDisplacement(boolean displacement) {
        this.displacement = displacement;
    }
    public boolean isDisplacement() { return displacement;}

    @CommandLine.Option(names = "--displacementphase",
            description = "all displacement phase coefficients, like TppPhase")
    public void setPhase(boolean phase) {
        this.phase = phase;
    }
    public boolean isPhase() { return phase;}

    @CommandLine.Option(names = "--fsrf",
            description = "all free surface receiver functions, like FreeRecFuncPz")
    public void setFreeSurfRF(boolean fsrf) {
        this.fsrf = fsrf;
    }
    public boolean isFreeSurfRF() { return fsrf;}

    @CommandLine.Option(names = "--angles",
            description = "all angle coefficients, like TpAngle")
    public void setAngles(boolean angles) {
        this.angles = angles;
    }
    public boolean isAngles() { return angles;}

    public boolean isAbsolute() {
        return absolute;
    }

    @CommandLine.Option(names = "--abs", description = "absolute value of amplitude factor")
    public void setAbsolute(boolean absolute) {
        this.absolute = absolute;
    }

    @CommandLine.Option(names = "--layer",
            arity="6",
            paramLabel =  "vp vs rho vp vs rho",
            hideParamSyntax = true,
            description = "inbound and transmitted layer parameters, vp, vs, rho, vp, vs, rho"
    )
    public void setLayerParams(double[] params) {
        if (params.length == 0) {
            velocityDiscontinuity = null;
        } else if (params.length != 6) {
            throw new CommandLine.ParameterException(spec.commandLine(), "layer params must be 6 numbers, inbould vp, vs, rho, transmitted vp, vs, rho");
        } else {
            velocityDiscontinuity = new VelocityDiscontinuity(params);
        }
    }

    VelocityDiscontinuity velocityDiscontinuity = null;


    public DegRayParam getxAxisType() {
        return xAxisType;
    }

    @CommandLine.Option(names = "-x",
            paramLabel = "type",
            description = "X axis data type, one of ${COMPLETION-CANDIDATES}, default is ${DEFAULT-VALUE}",
            defaultValue = "degree")
    public void setxAxisType(DegRayParam xAxisType) {
        this.xAxisType = xAxisType;
    }

    public List<ReflTransAxisType> getyAxisType() {
        return yAxisType;
    }

    @CommandLine.Option(names = "-y",
            paramLabel = "type",
            description = "Y axis data type, one or more of ${COMPLETION-CANDIDATES}, default is all displacement coef.",
            arity = "1..*")
    public void setyAxisType(List<ReflTransAxisType> yAxisType) {
        this.yAxisType.addAll(yAxisType);
    }

    public double[] getxAxisMinMax() {
        return xAxisMinMax;
    }

    @CommandLine.Option(names = "--xminmax",
            arity = "2",
            paramLabel = "x",
            description = "min and max x axis for plotting")
    public void setxAxisMinMax(double[] xAxisMinMax) {
        this.xAxisMinMax = xAxisMinMax;
    }

    public double[] getyAxisMinMax() {
        return yAxisMinMax;
    }

    @CommandLine.Option(names = "--yminmax",
            arity = "2",
            paramLabel = "y",
            description = "min and max y axis for plotting")
    public void setyAxisMinMax(double[] yAxisMinMax) {
        this.yAxisMinMax = yAxisMinMax;
    }

    @CommandLine.Mixin
    LegendArgs legendArgs = new LegendArgs();

    @CommandLine.Mixin
    ColoringArgs coloring = new ColoringArgs();

    String modelType;

    protected String depthName = null;
    protected double depth = -1.0;

    protected double angleStep = 1.0;
    protected double rayparamStep = 0.001;

    public enum DegRayParam {
        degree,
        rayparam;

        public static String labelFor(DegRayParam val) {
            switch (val) {
                case rayparam:
                    return "Ray Parameter (s/km)";
                case degree:
                    return "Incident Angle (deg)";
                default:
                    return val.name();
            }
        }
    }

    protected DegRayParam xAxisType = DegRayParam.degree;
    protected List<ReflTransAxisType> yAxisType = new ArrayList<>();
    protected double[] xAxisMinMax = new double[0];
    protected double[] yAxisMinMax = new double[0];

    protected double step = -1.0;
    protected Boolean indown = null;
    protected boolean inpwave = false;
    protected boolean inswave = false;
    protected boolean inshwave = false;
    protected boolean absolute = false;
    protected boolean angles = false;
    protected boolean energyflux = false;
    protected boolean displacement = false;
    protected boolean phase = false;
    protected boolean fsrf = false;

    public boolean isLinearRayParam() {
        return xAxisType == DegRayParam.rayparam;
    }


    @CommandLine.Option(names = "--anglestep",
            paramLabel = "deg",
            description = "step in degrees when x is degrees")
    public void setAngleStep(double angleStep) {
        this.angleStep = angleStep;
    }

    public double getAngleStep() {
        return angleStep;
    }

    public double getRayparamStep() {
        return rayparamStep;
    }

    @CommandLine.Option(names = "--rpstep",
            paramLabel = "s/km",
            description = "step in ray param when x is ray param")
    public void setRayparamStep(double rayparamStep) {
        this.rayparamStep = rayparamStep;
    }

    @CommandLine.Mixin
    ModelArgs modelArgs = new ModelArgs();

    public ModelArgs getModelArgs() { return modelArgs;}

}

@FunctionalInterface
interface CalcReflTranFunction<T, R> {
    R apply(T t) throws VelocityModelException;
}
