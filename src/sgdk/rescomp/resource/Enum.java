package sgdk.rescomp.resource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import sgdk.rescomp.Resource;

public class Enum extends sgdk.rescomp.Resource {
  private String id;
  private ArrayList<String> enumStrings;
  private String prefix;

  public Enum(String id, ArrayList<String> enumStrings, String prefix) {
    this.id = id;
    this.enumStrings = enumStrings;
    this.prefix = prefix;
    super(id);
  }

  @Override
  public void out(ByteArrayOutputStream outB, StringBuilder outS, StringBuilder outH) throws IOException {
    if (outH != null) {
      String outName = id;
      String outData = enumStrings.stream()
        .map(s -> prefix + s.toUpperCase())
        .collect(Collectors.joining(","));
      outH.append("typedef enum { " + outData + " } " + outName + "; \n");
    }
  }

  public int totalSize() {
    return 0;
  }

  public int shallowSize() {
    return 0;
  }

  public boolean internalEquals(Object obj) {
    return false;
  }

  @Override
  public int internalHashCode() {
    return id.hashCode();
  }

  @Override
  public List<Bin> getInternalBinResources() {
    return new ArrayList<>(); // No binary resources, data is output directly
  }
}
