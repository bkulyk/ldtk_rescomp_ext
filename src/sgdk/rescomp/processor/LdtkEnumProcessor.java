package sgdk.rescomp.processor;

import java.security.InvalidParameterException;

import javax.print.attribute.standard.Compression;

import sgdk.rescomp.Compiler;
import sgdk.rescomp.Processor;
import sgdk.rescomp.Resource;
import sgdk.rescomp.type.LDTK.LDTKDoc;
import sgdk.rescomp.type.LDTK.LDTKLevel;
import sgdk.rescomp.resource.Enum;
import sgdk.tool.FileUtil;

public class LdtkEnumProcessor implements Processor {
  // @Override
  public String getId() {
    return "LDTK_ENUM";
  }

  // @Override
  public Resource execute(String[] fields) throws Exception {
    System.out.println(fields.length);

    if (fields.length < 3) {
      System.out.println("Wrong LDTK_ENUM definition");
      System.out.println("LDTK_ENUM name \"ldtk_file\" \"level_id\" \"layer_id\" [ts_compression [map_compression [map_base [ordering]]]]");
      System.out.println("  name              Map variable name");
      System.out.println("  ldtk_file         path of the input ldtk file (LDtk json file)");
      System.out.println("  enum_name         name of the enum from the LDtk file");
      System.out.println("  prefix            prefix to be added to enum values defaults to \"\"");
      return null;
    }

    final String id = fields[1];
    final String fileIn = FileUtil.adjustPath(Compiler.resDir, fields[2]);
    final String enumName = fields[3];
    final String prefix = fields[4] == null ? "" : fields[4];

    Compiler.addResourceFile(fileIn);

    final LDTKDoc doc = new LDTKDoc(fileIn);

    // then build MAP from TMX Map
    return new Enum(id, doc.getEnum(enumName), prefix);
  }
}
