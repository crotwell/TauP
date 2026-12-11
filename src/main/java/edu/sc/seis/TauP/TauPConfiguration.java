package edu.sc.seis.TauP;

import edu.sc.seis.TauP.cmdline.ToolRun;
import io.github.wasabithumb.jtoml.JToml;
import io.github.wasabithumb.jtoml.comment.Comment;
import io.github.wasabithumb.jtoml.comment.Comments;
import io.github.wasabithumb.jtoml.except.TomlException;
import io.github.wasabithumb.jtoml.except.TomlIOException;
import io.github.wasabithumb.jtoml.key.TomlKey;
import io.github.wasabithumb.jtoml.value.TomlValue;
import io.github.wasabithumb.jtoml.value.array.TomlArray;
import io.github.wasabithumb.jtoml.value.primitive.TomlPrimitive;
import io.github.wasabithumb.jtoml.value.table.TomlTable;
import picocli.CommandLine;

import java.io.*;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.StringJoiner;

public class TauPConfiguration implements CommandLine.IDefaultValueProvider {

    protected static String defaultTomlFileName = "defaults.toml";

    /**
     * SHould be only used by picocli command for getting defaults. Others should use
     * TauPConfiguration.loadDefaults()
     */
    public TauPConfiguration() {
    }
    public TauPConfiguration(TomlTable config) {
        TauPConfiguration.merge(config, userDefaults);
    }


    /**
     * loads the configuration from a file. First the default configuration is loaded
     * from the distribution jar file, then the users properties are loaded,
     * overwriting the default values. This uses ".taup.toml" or ".taup" in the users home
     * directory. If neither can be found then the default Properties object is
     * returned unmodified.
     * <p>
     * A special case is made for the taup.model.path property. If it is defined
     * in the system properties, then the system version is prepended to the
     * users version. This allows for setting system wide search paths on UNIX
     * via an environment variable, which is transformed into a property by the
     * sh scripts, while still allowing individual users as well as non-UNIX
     * systems to customize the search path.
     */
    public static TauPConfiguration loadDefaults() {

        return new TauPConfiguration(loadUserToml());
    }

    public static TomlTable loadDefaultToml() {
        TomlTable tomlConfig = TomlTable.create();
        // load default properties
        Class c;
        try {
            c = Class.forName("edu.sc.seis.TauP.TauPConfiguration");
        } catch (Exception ex) {
            // This should not happen.
            throw new RuntimeException(ex);
        }

        String packageName = "/edu/sc/seis/TauP";
        InputStream in = c.getResourceAsStream(packageName + "/"
                + defaultTomlFileName);
        if (in != null) {
            JToml toml = JToml.jToml();
            try (InputStream stream = new BufferedInputStream(in)) {
                tomlConfig = toml.read(stream);
            } catch (TomlIOException e) {
                // Underlying stream raised an exception,
                throw new RuntimeException(e.getCause());
            } catch (TomlException e) {
                // Parsing error
                throw new RuntimeException("unable to parse default toml", e);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        } else {
            Alert.warning("Warning: unable to load default configuration properties from jar, " + packageName + "/" + defaultTomlFileName);
        }
        return tomlConfig;
    }

    public static TomlTable loadUserToml() {
        TomlTable tomlConfig = loadDefaultToml();

        // append/overwrite with user's directory, .taup.toml or .taup
        File userToml = new File(System.getProperty("user.home")
                + FileSystems.getDefault().getSeparator() + ".taup.toml");
        File userProps = new File(System.getProperty("user.home")
                + FileSystems.getDefault().getSeparator() + ".taup");

        if (userToml.exists()) {
            JToml toml = JToml.jToml();
            TomlTable userConfig = toml.read(userToml);
            merge(userConfig, tomlConfig);
        } else if (userProps.exists()) {
            try {
                Properties applicationProps = new Properties();
                applicationProps.load(new FileInputStream(userProps));
                merge(applicationProps, tomlConfig);
            } catch (FileNotFoundException ee) {
                // file doesn't exist, so go on
            } catch (IOException ee) {
                Alert.error("Unable to read configuration from "+userProps.getPath(), ee.getMessage());
                if (TauPConfig.DEBUG) {
                    ee.printStackTrace();
                }
            }
        }

        // check for taup.model.path in system properties
        String taupPath = "taup.model.path";
        Properties sysProps = System.getProperties();
        if(sysProps.containsKey(taupPath)) {
            TomlKey tkey = TomlKey.parse(taupPath);
            String[] sysPath = sysProps.getProperty(taupPath).split(sysProps.getProperty("path.separator"));
            TomlArray pathList;
            if(tomlConfig.contains(tkey)) {
                pathList = tomlConfig.get(tkey).asArray();
            } else {
                pathList = TomlArray.create();
            }
            for (int i = sysPath.length-1; i>=0; i--) {
                pathList.add(0, TomlPrimitive.of(sysPath[i]));
            }
        }
        return tomlConfig;
    }

    public static void merge(Properties props, TomlTable to) {
        List<String> stringKeys = List.of("taup.model.name");
        for (String key : props.stringPropertyNames()) {
            TomlKey tkey = TomlKey.parse(key);
            String val = props.getProperty(key);
            TomlValue tval = TomlPrimitive.of(val);
            // precision keys are ints
            if (tkey.size() == 3 && tkey.get(2).equals("precision")) {
                tkey = TomlKey.literal(List.of(tkey.get(0), tkey.get(2), tkey.get(1)));
                tval = TomlPrimitive.of(Integer.parseInt(val));
            } else if (tkey.size() == 5 && tkey.get(4).equals("precision")) {
                tkey = TomlKey.literal(List.of(tkey.get(0), tkey.get(1), tkey.get(2), tkey.get(4), tkey.get(3)));
                tval = TomlPrimitive.of(Integer.parseInt(val));
            }
            if (key.equals("taup.phase.list")) {
                TomlArray tarr = TomlArray.create();
                tval = tarr;
                String[] splitPhases = val.split(",");
                for (int i = 0; i < splitPhases.length; i++) {
                    tarr.add(splitPhases[i]);
                }
            } else if (key.equals("taup.create.allowInnerCoreS")) {
                tval = TomlPrimitive.of(Boolean.parseBoolean(val));
            } else if (stringKeys.contains(key)) {
                // tval already ok
            } else {
                // assume float/double
                tval = TomlPrimitive.of(Double.parseDouble(val));
            }
            if (to.contains(tkey)) {
                copyComments(to.get(tkey), tval);
            }
            to.put(tkey, tval);
        }
    }

    static void copyComments(TomlValue from, TomlValue to) {
        Comments toComments = to.comments();
        Comments fromComments = from.comments();
        for (Comment c : fromComments.all()) {
            toComments.add(c);
        }
    }

    public static TomlTable loadCmdToml(Path tomlfile) {
        JToml toml = JToml.jToml();
        return toml.read(tomlfile);
    }

    public static TomlTable getConfig() {
        return userDefaults;
    }

    public static boolean containsKey(String key) {
        return getConfig().contains(key);
    }

    public static String getProperty(String key) {
        TomlKey tkey = TomlKey.parse(key);
        if (getConfig().contains(tkey)) {
            TomlValue tval = getConfig().get(tkey);
            if (tval.isPrimitive()) {
                return tval.asPrimitive().asString();
            } else {
                throw new IllegalArgumentException("value for key "+key+" is not a string");
            }
        } else {
            return null;
        }
    }

    public static String getProperty(String key, String defaultValue) {
        String val = getProperty(key);
        if (val == null) {
            val =  defaultValue;
        }
        return val;
    }

    public static void setProperty(String key, String val) {
        TomlKey tkey = TomlKey.parse(key);
        getConfig().put(tkey, TomlPrimitive.of(val));
    }

    public static void merge(TomlTable from, TomlTable to) {
        for (TomlKey key : from.keys(false)) {
            TomlValue val = from.get(key);
            if (to.contains(key) && val.isTable()) {
                merge(val.asTable(), to.get(key).asTable());
            } else {
                to.put(key, val);
            }
        }
    }

    @Override
    public String defaultValue(CommandLine.Model.ArgSpec argSpec) throws Exception {
        if (argSpec.isOption()) {
            CommandLine.Model.OptionSpec option = (CommandLine.Model.OptionSpec) argSpec;
            if ("--phase".equals(option.longestName())) {
                if (ToolRun.FIND.equals(tool)) {
                    // find has no default phases
                    return "";
                }
                if (ToolRun.REFLTRANSPLOT.equals(tool)) {
                    // refltrans --phase meaning different has no default phases
                    return "";
                }
                TomlArray phaseList = systemDefaults.get(TomlKey.parse("taup.phase.list")).asArray();
                StringJoiner sj = new StringJoiner(",", "", "");
                for (TomlValue tval : phaseList) {
                    sj.add(tval.asPrimitive().asString());
                }
                return sj.toString();
            } else if ("--model".equals(option.longestName())) {
                if (ToolRun.DISCON.equals(tool) || ToolRun.VPLOT.equals(tool)) {
                    // discon and velplot have no default model as may be --nd or --tvel
                    // adding iasp91 handled by getter
                    return "";
                }
                return systemDefaults.get(TomlKey.parse("taup.model.name")).asPrimitive().asString();
            }
        }
        return null;
    }

    public static void setTool(String tauPTool) {
        tool = tauPTool;
    }

    static String tool = null;

    public static TomlTable systemDefaults = loadDefaultToml();
    public static TomlTable userDefaults = loadUserToml();

}
