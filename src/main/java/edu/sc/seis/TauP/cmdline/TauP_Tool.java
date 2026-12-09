package edu.sc.seis.TauP.cmdline;

import java.io.*;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.Callable;

import edu.sc.seis.TauP.*;
import edu.sc.seis.TauP.cmdline.args.AbstractOutputTypeArgs;
import edu.sc.seis.TauP.cmdline.args.ColoringArgs;
import io.github.wasabithumb.jtoml.value.table.TomlTable;
import picocli.CommandLine;

/**
 * Base class for tools within the TauP Toolkit.
 */
public abstract class TauP_Tool implements Callable<Integer> {

    /* Constructors */

    public TauP_Tool(AbstractOutputTypeArgs outputTypeArgs) {
        this.abstractOutputTypeArgs = outputTypeArgs;
        toolProps = TauP_Tool.configDefaults();
    }

    /**
     * Computes a result, or throws an exception if unable to do so.
     *
     * @return computed result
     * @throws Exception if unable to compute a result
     */
    @Override
    public Integer call() throws Exception {
        Outputs.configure(toolProps);
        SeismicPhaseFactory.configure(toolProps);
        ColoringArgs.configure(toolProps);
        init();
        try {
            validateArguments();
        } catch ( TauPException | IllegalArgumentException e) {
            if (spec != null ) {
                throw new CommandLine.ParameterException(spec.commandLine(), e.getMessage(), e);
            } else {
                throw e;
            }
        }
        start();
        return 0;
    }

    /**
     * Turns on debugging output.
     *
     * @param debug on or off
     * */
    @CommandLine.Option(names="--debug", description="enable debugging output")
    public void setDEBUG(boolean debug) {
        TauPConfig.DEBUG = debug;
    }

    public boolean isDEBUG() {
        return TauPConfig.DEBUG;
    }

    /**
     * Turns on verbose output.
     *
     * @param verbose on or off
     */
    @CommandLine.Option(names="--verbose", description="enable verbose output")
    public void setVerbose(boolean verbose) {
        TauPConfig.VERBOSE = verbose;
    }

    public boolean isVerbose() {
        return TauPConfig.VERBOSE || TauPConfig.DEBUG;
    }

    @CommandLine.Option(names = {"--help"}, usageHelp = true, description = "display this help message")
    boolean usageHelpRequested;

    public List<String> getCmdLineArgs() {
        return spec.commandLine().getParseResult().expandedArgs();
    }

    protected TauPConfiguration toolProps;

    public static TauPConfiguration configDefaults() {
        TauPConfiguration toolProps;
        try {
            toolProps = TauPConfiguration.loadDefaults();
        } catch(Exception e) {
            Alert.warning("Unable to load properties, using defaults.",
                          e.getMessage());
            toolProps = new TauPConfiguration(TauPConfiguration.systemDefaults);
        }
        Outputs.configure(toolProps);
        SeismicPhaseFactory.configure(toolProps);
        return toolProps;
    }
    
    public abstract String getOutputFormat();

    public AbstractOutputTypeArgs abstractOutputTypeArgs;

    /** usually one of TEXT or JSON. Subclasses may add
     * additional types, for example CSV, GMT or SVG.
     * @param val output format for results
     */
    public void setOutputFormat(String val) {
        abstractOutputTypeArgs.setOutputFormat(val);
    }
    
    public void setOutFileBase(String outFileBase) {
        abstractOutputTypeArgs.setOutFileBase(outFileBase);
    }
    
    public String getOutFileExtension() {
        return abstractOutputTypeArgs.getOutFileExtension() ;
    }
    
    public void setOutFileExtension(String outFileExtension) {
        abstractOutputTypeArgs.setOutFileExtension(outFileExtension);
    }

    @CommandLine.Option(names = "--prop", description = "load defaults from properties file")
    public void setToolPropsFilename(String filename) throws IOException {
        File f = new File(filename);
        if (! f.exists()) {
            throw new FileNotFoundException(filename); // ToDo better error msg
        }
        TomlTable configToml = toolProps.getConfig();
        Reader r = new BufferedReader(new FileReader(f));
        Properties userProps = new Properties();
        userProps.load(r);
        TauPConfiguration.merge(userProps, configToml);
        toolProps = new TauPConfiguration(configToml);
    }

    @CommandLine.Option(names = "--config", description = "load defaults from toml file")
    public void setToolTomlFilename(String filename) throws IOException {
        File f = new File(filename);
        if (! f.exists()) {
            throw new FileNotFoundException(filename); // ToDo better error msg
        }
        TomlTable configToml = toolProps.getConfig();
        TomlTable userToml = TauPConfiguration.loadToml(f.toPath());
        TauPConfiguration.merge(userToml, configToml);
        toolProps = new TauPConfiguration(configToml);
    }

    public abstract void init() throws TauPException;
    public abstract void start() throws IOException, TauPException;
    public abstract void destroy() throws TauPException;
    
    public static String toolNameFromClass(Class toolClass) {
        String className = toolClass.getName();
        className = className.substring(className.lastIndexOf('.') + 1);
        String toolName = className;

        if (toolClass.equals(TauP_VelocityPlot.class) ) {
            toolName = "taup velplot";
        } else if (toolClass.equals(TauP_VelocityMerge.class) ) {
            toolName = "taup velmerge";
        } else if (toolClass.equals(TauP_PhaseDescribe.class) ) {
            toolName = "taup phase";
        } else if (toolClass.equals(TauP_VelocityDison.class) ) {
            toolName = "taup discon";
        } else if (toolClass.equals(TauP_ReflTransPlot.class) ) {
            toolName = "taup refltrans";
        } else if (toolName.startsWith("TauP_")) {
            toolName = toolName.replace('_', ' ');
        } else {
            throw new IllegalArgumentException("TauP tool class "+className+" not known");
        }
        
        return toolName.toLowerCase();
    }

    public abstract void validateArguments() throws TauPException;

    public static final String OPTIONS_HEADING = "%nOptions:%n%n";
    public static final boolean ABREV_SYNOPSIS = false;


    /**
     * injected by picocli
     *
     */
    @CommandLine.Spec
    CommandLine.Model.CommandSpec spec;
}
