package com.campusfix;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class DuplicateRulesTest {
    final DuplicateRules rules=new DuplicateRules(30,24,3,30,15,35,15,5,65,85);
    DuplicateRules.Score compare(String a,String b) {return rules.score(a,a,b,b,null,null,45,true,false);}

    @Test void wordingAndAge() {
        assertThat(compare("Ceiling fan stopped rotating","Classroom fan is not functioning").level()).isEqualTo("HIGH_MATCH");
        assertThat(compare("Water leaking from pipe","Pipeline has a leakage problem")).isNotNull();
        assertThat(compare("Projector not displaying","Projector screen remains blank")).isNotNull();
        assertThat(compare("Classroom light damaged","Damaged classroom light")).isNotNull();
        assertThat(compare("Fan is working","Fan is not working")).isNull();
        assertThat(compare("Broken fan 2","Broken fan 3")).isNull();
        assertThat(compare("Broken fan","Broken door")).isNull();
        assertThat(compare("Broken left chair","Broken right chair")).isNull();
        assertThat(compare("Fan making noise","Fan stopped rotating")).isNull();
        assertThat(compare("","")).isNull();
        assertThat(rules.score("Door","broken","Fan","broken",.98,1.,0,true,true)).isNull();
    }
    @Test void weightsAndBoundaries() {
        assertThat(rules.level(64)).isEqualTo("LOW_MATCH");
        assertThat(rules.level(65)).isEqualTo("POSSIBLE_MATCH");
        assertThat(rules.level(84)).isEqualTo("POSSIBLE_MATCH");
        assertThat(rules.level(85)).isEqualTo("HIGH_MATCH");
        assertThatThrownBy(()->new DuplicateRules(30,24,3,30,15,35,15,5,85,65)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new DuplicateRules(30,24,3,30,15,0,15,5,65,85)).isInstanceOf(IllegalArgumentException.class);
        assertThat(rules.score("Fan","broken","Fan","broken",null,null,0,true,false).score()).isEqualTo(100);
        assertThat(rules.score("Fan","motor stalled","Fan","unable to turn",.87,null,0,true,false).reasons()).contains("Similar meaning");
    }
    private byte[] sample(int size,int brightness) throws Exception {
        var image=new java.awt.image.BufferedImage(size,size,java.awt.image.BufferedImage.TYPE_INT_RGB);
        for(int x=0;x<size;x++) for(int y=0;y<size;y++)
            image.setRGB(x,y,(20+brightness+(int)(160*Math.abs(Math.sin(4.*x/size))))*0x010101);
        var output=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image,"png",output);
        return output.toByteArray();
    }
    @Test void resizedAndBrightenedImages() throws Exception {
        var a=sample(100,0); var b=sample(200,15);
        var first=new ComplaintSimilarity.Photo(EvidenceController.digest(a),AiSimilarityClient.localFingerprint(a));
        var second=new ComplaintSimilarity.Photo(EvidenceController.digest(b),AiSimilarityClient.localFingerprint(b));
        assertThat(first.exact()).isNotEqualTo(second.exact());
        assertThat(ComplaintSimilarity.image(List.of(first),List.of())).isNull();
        assertThat(ComplaintSimilarity.image(List.of(first),List.of(first))).isEqualTo(1.);
        assertThat(ComplaintSimilarity.image(List.of(first),List.of(second))).isBetween(.85,.99);
        assertThat(AiSimilarityClient.localFingerprint(new byte[20])).isNull();
    }
}
