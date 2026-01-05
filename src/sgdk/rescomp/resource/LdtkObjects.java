package sgdk.rescomp.resource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

import sgdk.rescomp.Resource;
import sgdk.tool.FileUtil;

public class LdtkObjects extends Resource {
  public final String ldtkFile;
  public final String levelIdentifier;
  public final String layerName;
  public final String fieldDefs;
  public final String sortBy;
  public final String declType;
  public final String typeFilter;

  // Parsed data
  private List<Map<String, Object>> objects;
  private List<FieldDefinition> fields;

  static class FieldDefinition {
    String name;
    String type; // u8, u16, u32, s8, s16, s32, f32

    FieldDefinition(String name, String type) {
      this.name = name;
      this.type = type;
    }

    int getSize() {
      switch (type) {
        case "u8":
        case "s8":
          return 1;
        case "u16":
        case "s16":
          return 2;
        case "u32":
        case "s32":
        case "f32":
          return 4;
        default:
          return 2;
      }
    }
  }

  public LdtkObjects(String id, String ldtkFile, String levelIdentifier,
      String layerName, String fieldDefs, String sortBy,
      String declType, String typeFilter) throws Exception {
    super(id);

    this.ldtkFile = ldtkFile;
    this.levelIdentifier = levelIdentifier;
    this.layerName = layerName;
    this.fieldDefs = fieldDefs;
    this.sortBy = sortBy;
    this.declType = declType != null ? declType : id + "_obj";
    this.typeFilter = typeFilter;

    parseFieldDefinitions();
    parseLdtkFile();
  }

  private void parseFieldDefinitions() {
    fields = new ArrayList<>();

    if (fieldDefs == null || fieldDefs.isEmpty()) {
      return;
    }

    String[] fieldPairs = fieldDefs.split(";");
    for (String pair : fieldPairs) {
      pair = pair.trim();
      if (pair.isEmpty())
        continue;

      String[] parts = pair.split(":");
      if (parts.length == 2) {
        fields.add(new FieldDefinition(parts[0].trim(), parts[1].trim()));
      }
    }
  }

  private void parseLdtkFile() throws Exception {
    // Rescomp working directory is project root, but paths are relative to res
    // folder
    String fullPath = "res/" + ldtkFile;

    byte[] fileData = FileUtil.load(fullPath, false);
    if (fileData == null) {
      throw new IllegalArgumentException(
          "Failed to load LDTK file: " + fullPath + " (file not found or cannot be read)");
    }
    String content = new String(fileData, "UTF-8");
    JSONObject root = new JSONObject(content);

    // Load enum definitions for converting enum strings to integers
    Map<String, Map<String, Integer>> enumMaps = new HashMap<>();
    JSONObject defs = root.getJSONObject("defs");
    JSONArray enums = defs.getJSONArray("enums");
    for (int i = 0; i < enums.length(); i++) {
      JSONObject enumDef = enums.getJSONObject(i);
      String enumId = enumDef.getString("identifier");
      Map<String, Integer> valueMap = new HashMap<>();
      JSONArray values = enumDef.getJSONArray("values");
      for (int j = 0; j < values.length(); j++) {
        JSONObject value = values.getJSONObject(j);
        valueMap.put(value.getString("id"), j);
      }
      enumMaps.put(enumId, valueMap);
    }

    JSONArray levels = root.getJSONArray("levels");

    // Find the specified level
    JSONObject targetLevel = null;
    for (int i = 0; i < levels.length(); i++) {
      JSONObject level = levels.getJSONObject(i);
      if (level.getString("identifier").equals(levelIdentifier)) {
        targetLevel = level;
        break;
      }
    }

    if (targetLevel == null) {
      throw new IllegalArgumentException("Level '" + levelIdentifier + "' not found");
    }

    // Find the entity layer
    JSONArray layerInstances = targetLevel.getJSONArray("layerInstances");
    JSONObject entityLayer = null;

    for (int i = 0; i < layerInstances.length(); i++) {
      JSONObject layer = layerInstances.getJSONObject(i);
      if (layer.getString("__identifier").equals(layerName) &&
          layer.getString("__type").equals("Entities")) {
        entityLayer = layer;
        break;
      }
    }

    if (entityLayer == null) {
      throw new IllegalArgumentException("Entity layer '" + layerName + "' not found");
    }

    // Parse entities
    objects = new ArrayList<>();
    JSONArray entityInstances = entityLayer.getJSONArray("entityInstances");

    for (int i = 0; i < entityInstances.length(); i++) {
      JSONObject entity = entityInstances.getJSONObject(i);

      // Apply type filter if specified
      if (typeFilter != null && !typeFilter.isEmpty()) {
        String entityType = entity.getString("__identifier");
        if (!entityType.equals(typeFilter)) {
          continue;
        }
      }

      Map<String, Object> obj = new HashMap<>();

      // Get position
      JSONArray px = entity.getJSONArray("px");
      double x = px.getDouble(0);
      double y = px.getDouble(1);

      obj.put("x", x);
      obj.put("y", y);

      // Get field values
      JSONArray fieldInstances = entity.getJSONArray("fieldInstances");
      for (int j = 0; j < fieldInstances.length(); j++) {
        JSONObject field = fieldInstances.getJSONObject(j);
        String fieldName = field.getString("__identifier");

        if (!field.isNull("__value")) {
          Object value = field.get("__value");

          // Convert enum strings to integer indices
          String fieldType = field.getString("__type");
          if (fieldType.startsWith("LocalEnum.")) {
            String enumName = fieldType.substring("LocalEnum.".length());
            if (value instanceof String && enumMaps.containsKey(enumName)) {
              Map<String, Integer> enumMap = enumMaps.get(enumName);
              Integer enumIndex = enumMap.get((String) value);
              if (enumIndex != null) {
                value = enumIndex;
              }
            }
          }

          obj.put(fieldName, value);
        }
      }

      objects.add(obj);
    }

    // Sort if requested
    if (sortBy != null && !sortBy.isEmpty()) {
      String sortField = sortBy.replace("sortby:", "").trim();
      objects.sort((a, b) -> {
        double aVal = getNumericValue(a.get(sortField));
        double bVal = getNumericValue(b.get(sortField));
        return Double.compare(aVal, bVal);
      });
    }
  }

  private double getNumericValue(Object obj) {
    if (obj instanceof Number) {
      return ((Number) obj).doubleValue();
    }
    return 0;
  }

  @Override
  public int internalHashCode() {
    return ldtkFile.hashCode() ^ levelIdentifier.hashCode() ^ layerName.hashCode();
  }

  @Override
  public boolean internalEquals(Object obj) {
    if (obj instanceof LdtkObjects) {
      LdtkObjects other = (LdtkObjects) obj;
      return ldtkFile.equals(other.ldtkFile) &&
          levelIdentifier.equals(other.levelIdentifier) &&
          layerName.equals(other.layerName);
    }
    return false;
  }

  @Override
  public List<Bin> getInternalBinResources() {
    return new ArrayList<>(); // No binary resources, data is output directly
  }

  @Override
  public int shallowSize() {
    return objects.size() * getObjectSize();
  }

  @Override
  public int totalSize() {
    return shallowSize();
  }

  private int getObjectSize() {
    int size = 0;
    for (FieldDefinition field : fields) {
      size += field.getSize();
    }
    return size;
  }

  @Override
  public void out(ByteArrayOutputStream outB, StringBuilder outS, StringBuilder outH) throws IOException {
    if (outH != null) {
      // Don't output typedef - assume it's already defined elsewhere
      // Output count constant for convenience
      String countName = id.toUpperCase() + "_COUNT";
      outH.append("#define " + countName + " " + objects.size() + "\n");
      // Output as array of pointers to match TMX OBJECTS format
      outH.append("extern const " + declType + "* " + id + "[" + objects.size() + "];\n");
    }

    // Output pointer array
    outS.append("    .global " + id + "\n");
    outS.append("    .align 2\n");
    outS.append(id + ":\n");

    // Output pointers to each object
    for (int i = 0; i < objects.size(); i++) {
      outS.append("    dc.l    " + id + "_entry" + i + "\n");
    }

    // Output actual object data
    for (int i = 0; i < objects.size(); i++) {
      outS.append("\n    .align 2\n");
      outS.append(id + "_entry" + i + ":\n");

      Map<String, Object> obj = objects.get(i);
      for (FieldDefinition field : fields) {
        Object value = obj.get(field.name);
        String directive = getDirective(field.type);
        String valueStr = formatValue(value, field.type);
        outS.append("    " + directive + "    " + valueStr + "\n");
      }
    }
  }

  private String getCType(String type) {
    switch (type) {
      case "u8":
        return "u8";
      case "s8":
        return "s8";
      case "u16":
        return "u16";
      case "s16":
        return "s16";
      case "u32":
        return "u32";
      case "s32":
        return "s32";
      case "f32":
        return "fix32";
      default:
        return "u16";
    }
  }

  private String getDirective(String type) {
    switch (type) {
      case "u8":
      case "s8":
        return "dc.b";
      case "u16":
      case "s16":
        return "dc.w";
      case "u32":
      case "s32":
      case "f32":
        return "dc.l";
      default:
        return "dc.w";
    }
  }

  private String formatValue(Object value, String type) {
    if (value == null)
      return "0";

    // Don't convert to fix32 - TMX OBJECTS just outputs raw integer values
    // even for f32 types. The conversion happens at runtime.
    double numVal = getNumericValue(value);
    return String.valueOf((int) numVal);
  }
}