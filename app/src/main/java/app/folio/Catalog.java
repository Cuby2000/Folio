package app.folio;

import java.util.*;

// Base IDs are permanent recording and preference keys. Never recycle them.
final class Catalog {
    static final Map<Integer,Catalog> packs=new LinkedHashMap<>();
    final int base,bytes,count;
    final String key,hash,tokens,name;
    final Locale locale;
    Catalog(int base,String key,int bytes,String hash,String tokens,int count){
        this.base=base;this.key=key;this.bytes=bytes;this.hash=hash;this.tokens=tokens;this.count=count;
        String[] parts=key.split("-");
        locale=Locale.forLanguageTag(parts[0].replace('_','-'));
        String label=parts[1].replace('_',' ');
        name=Character.toUpperCase(label.charAt(0))+label.substring(1);
        packs.put(base,this);
    }
    String title(int id){
        return name+(name.equals("Mls")||name.equals("Talesyntese")?" "+locale.getCountry():"")+
            (count>1?" · "+(id-base+1):"");
    }
    String source(){return "https://huggingface.co/csukuangfj/vits-piper-"+key;}
    static Catalog of(int id){return packs.get(id/1000*1000);}
    static int recommended(String code){
        Catalog best=null;
        for(Catalog pack:packs.values())if(pack.locale.getLanguage().equals(code)){
            if(pack.key.endsWith("-medium") && pack.count==1)return pack.base;
            if(best==null)best=pack;
        }
        return best==null?-1:best.base;
    }
    static {
        new Catalog(10000,"ar_JO-kareem-medium",63201421,"f942091e1fdb7221b289256cc2238295b5472d326029532f79bb84836380fe53","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",1);
        new Catalog(11000,"ca_ES-upc_ona-medium",63201422,"94d4f83d80dcbb145004731d4da4335c3e250d6826f6ccf77e125d7cbc2e74cb","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(12000,"ca_ES-upc_pau-x_low",28130919,"8d1971e52e4dcacff40efe3aa758738c4658f7b52f56239d6bd9c41e9871d801","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(13000,"cs_CZ-jirka-medium",63201422,"d41a2b0a0d488c5796b8eed3403155ee0556b7642268111f655334df97e918b8","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",1);
        new Catalog(14000,"cy_GB-bu_tts-medium",77061481,"226f08a5ffb56a3cd820fee2c0b32ea4e89e27a980926e9bd6529a972976fa1b","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",7);
        new Catalog(15000,"cy_GB-gwryw_gogleddol-medium",63511164,"111e6eaabb0152e5a31065bd159ecd91d656b90eec6fee01b7c72440ec674717","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(16000,"da_DK-talesyntese-medium",63201421,"516ef8c4b8104610598bef078114437092d482c36f00e72b0b9b358d8db0916e","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(17000,"de_DE-eva_k-x_low",20628940,"824655adb0a6b77a3e290ccbf9a5a84618625586402579bbda98d914c3f56ae7","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(18000,"de_DE-karlsson-low",63104653,"8839435e5e51db084a479a2b78440227589e0aa3a87027ebc3b37c49826bb831","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(19000,"de_DE-kerstin-low",63104653,"c68bd25ba1cf1a0e92844a72615a5739b94eb176220dd4b229e05a2187c65789","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(20000,"de_DE-mls-medium",76961208,"e9ff11a6c83dfc362e88246d7e7923abbb73d39c40394d8e26c6f489ad927e9c","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",236);
        new Catalog(21000,"de_DE-pavoque-low",63104653,"bf23048ce3ebace924ac68a281a79919ae904978ee7f4aa957ad6e3ffdb179d6","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(22000,"de_DE-ramona-low",63104653,"80c84ca1829bea263930133f7b495c6de2b79fd689df82532cb1fc1974860b54","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(23000,"de_DE-thorsten-high",113895328,"d3d0f8fc180fd28b64a286452572e4ea0716e45ac068ee6ee678f89777034e39","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(24000,"de_DE-thorsten_emotional-medium",76746032,"f8b4cdda9488c19f17700e61dce9ff01f765693ae63accb1b2ca7fb602d201fe","82449830b618abdb4d2f1a2de38db6c322d906d4",8);
        new Catalog(25000,"el_GR-rapunzelina-low",63104667,"5aaa1b1ea2c94e90eed2f0f7f12989df22fa2e1c3b2d781b15e93c210943c20a","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(26000,"en_GB-alan-medium",63201430,"d907c48857000940104a9ad3248a94617df917d1a525c9495490fdbf87fd54b2","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(27000,"en_GB-alba-medium",63201430,"c904d007a8047ab13628b021351b983d0a2627c0d7a81c64a6fe9ad661adb1cf","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(28000,"en_GB-aru-medium",76754234,"809f360a8248600dafb53867c63008f51acaf7dd36009fcec65ec19c47188c25","82449830b618abdb4d2f1a2de38db6c322d906d4",12);
        new Catalog(29000,"en_GB-cori-high",114219480,"006bb4db48e066f7f1be91d218db3b76617a707196271694ca6455d7bbd13842","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(30000,"en_GB-jenny_dioco-medium",63201430,"bd5207a2752d8766a8b771437776fd7575031a9f9876eaf13b8db778b150993a","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(31000,"en_GB-northern_english_male-medium",63201430,"d23e7891af7062eb188283dba94866e25ffd5b01a0d9fb9a23c71a39b75b2308","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
        new Catalog(32000,"en_GB-semaine-medium",76737847,"9e4578375a86fd6354c03f4994f5d9494e57642ed2b60a91b71981e4fcc7abe0","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",4);
        new Catalog(33000,"en_GB-southern_english_female-low",63104662,"cf7f487689da2ec115cb5e9b5fb5ff4450f24e0c45565e0b72dd1eb4ed4caf65","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(34000,"en_GB-vctk-medium",76952891,"589b35f4acb05410179f0e46f34c2749634dde801b1e2883717782b100b6e9d5","82449830b618abdb4d2f1a2de38db6c322d906d4",109);
        new Catalog(35000,"en_US-amy-medium",63201425,"fbaa8e36d8f26fe6f3ebb65cab461e629d8b37a5b7c5fb78fb64317db73e1c25","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(36000,"en_US-arctic-medium",76766517,"aa9c402e72df169d32cecbefaf65f628b4028189cf1fa6384ebcd15778241d79","82449830b618abdb4d2f1a2de38db6c322d906d4",18);
        new Catalog(37000,"en_US-bryce-medium",63531507,"f9ad3c773102fc27b13f48e5a743bbc75de6036b07dfb8a5c84ec2cc24153a28","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(38000,"en_US-danny-low",63104657,"7261b828effcef958a1c9cd430ed62b9762e1c5d0a267d0358a465775a0c706a","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(39000,"en_US-hfc_female-medium",63201425,"6d8b3711715f17f29b9f0ded97571924ead9a06e300bfdf3680b014a51ddc9e5","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",1);
        new Catalog(40000,"en_US-hfc_male-medium",63201425,"2dba095f50970dddc4f6da704b25a9767f334011b369df2ef496690ab71ea23c","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",1);
        new Catalog(41000,"en_US-joe-medium",63201425,"c9dc0dd883bd662937e8986af97efb25636c557469bde904dc4fcc9344cd2918","544d02ab1abd9aca5bafb16a7ea295c2688731dd",1);
        new Catalog(42000,"en_US-john-medium",63531507,"7ab60237f77e06c8f32b811080b7ad82d23bc5bacc4bba2c35e58aeae6833364","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(43000,"en_US-kathleen-low",63104657,"fb7131b65c3d9c89ca06f6000f9c995291829dc8d4b8d72433914dcfd4315665","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(44000,"en_US-kristin-medium",63531507,"f9a5c375c70ddc33ccdb3969c76a4d7cc5255ac08119a312b0034a1d07041be6","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(45000,"en_US-kusal-medium",63201425,"d7b0e39e4e73fecff92e53221a63008f28e44d98993a94e549470130eae2ccee","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(46000,"en_US-l2arctic-medium",76778805,"61cca1b9929397bfaa448195dd585fe4cbed471d7d22bdb2e1cd0606ba60e38f","82449830b618abdb4d2f1a2de38db6c322d906d4",24);
        new Catalog(47000,"en_US-lessac-high",113895332,"1315b0b3746e9ff52f8ccc88d3d9eaa6c289001fc58951ed88c0fb3a0befe635","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(48000,"en_US-libritts-high",136673944,"c6c0eeb0bf6aa67875dd1d2b37d014357dee2aba96f5481686da522dc6b0b93a","112a2083f80b8eee7af6ca02e18f036d03ab1495",904);
        new Catalog(49000,"en_US-ljspeech-high",114199139,"fea8faae21240174e972568a004f1d7afb01a93dbc7b3a58c36ecdc1bae82e33","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(50000,"en_US-norman-medium",63531507,"fa06b6b8b280e176b17f8424e05ca12d0223eeac9a31c87230937fe7120fbe2a","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(51000,"en_US-ryan-high",120786923,"4343c10fd88301574d2012b3d006fa5fc8fdf18d04ca9564ef399eed180d8788","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(52000,"es_AR-daniela-high",113851893,"a9606e518795605fedc1d424154ddde1550eeee9df97786cb3efba3dabe971e7","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(53000,"es_ES-carlfm-x_low",28130919,"8a68b21d6133886129f057d0c568d342db4890113495f84d2e25bbcb7b1a37ce","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(54000,"es_ES-mls_10246-low",63104654,"4ca269892c94a61bcce7fe58c2444059b96b76e74427c36538d0d3611f5644bc","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(55000,"es_ES-mls_9972-low",63104654,"29cd34f8c8c7f176efd2e438e563847e8e7f37c33de994e0746fe839de432cc8","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(56000,"es_MX-ald-medium",63201426,"b5e77074846d97651421244167a11d53c762fa41f953de98ab21957a6036eab4","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(57000,"es_MX-claude-high",63122441,"f5eceb904655a60141037d957f21e6257efa93b8c8b7b818c0c57396217bcb1c","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(58000,"fa_IR-amir-medium",63531507,"5a832803df099857d92cf7ec1e340c7ef6910433f089d9aca9ff1ebf9b7fa6c5","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(59000,"fa_IR-ganji-medium",63145182,"28e66a8dfe4fb5662598d41b855c098ef844a81286956956b77eb121b3d63116","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(60000,"fa_IR-ganji_adabi-medium",63145182,"39eea519cc6fd580541edb86e33c7d049495c4fe2db0c61b86bf4e2e2f3bd39e","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(61000,"fa_IR-gyro-medium",63122437,"79646f0a1942d8be05562f4103da6470bcf69337e65bd8a1ec95afe1c6a89e6b","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(62000,"fa_IR-reza_ibrahim-medium",63153775,"c3e12eae4c435d39bee2dc0b870cbace6eb0e7b7c5d34c34521f9a12b1cdade4","3bf01b396f95ab19b41537597f57e9af4897b3c8",1);
        new Catalog(63000,"fi_FI-harri-medium",63201422,"0f57368660befcb6a1c2d25547cff9fcd1fdc2edb3241676f0117c09ecb8e9b6","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(64000,"fr_FR-gilles-low",63104653,"f5759ae5495cf6aa55bd87f30274a13b346f30935b21aeca54c1f66faac69e21","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(65000,"fr_FR-mls-medium",76733879,"cb02104afedb7d38252ec3a6efb1343451926652d07f4e2d1f033c9e65753bcd","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",125);
        new Catalog(66000,"fr_FR-mls_1840-low",63104653,"d2a21a581b0ced17aa447522ee3872bbcd6a117ce7086d78433cc41429a043e8","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(67000,"fr_FR-siwis-medium",63201421,"830f55d861ce7c8a442fd5593890ff5ee50c9d5efd4c4f42d24d537fe46d2d52","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(68000,"fr_FR-tom-medium",63511165,"68a48123f8b532974b75cd2bebaaaed190916ee00d00e809ea74b45ea3efabc7","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(69000,"fr_FR-upmc-medium",76733742,"a2c792f2be60d403f5d2e379b97eff26a32299435e75f9d65c8f59421957fff0","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",2);
        new Catalog(70000,"hi_IN-pratham-medium",63145178,"1d77908e8ab724c813c5cefaa48feadc9f2670ec5d145f83bade981c428740a0","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(71000,"hi_IN-priyamvada-medium",63145178,"8871f3e07adb6ca490f8dbcd3956a8647c53c35b5d0a1c2a8d097b3bf721a31b","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(72000,"hi_IN-rohan-medium",62946428,"353d2a20bdb6dd03b74e1aff82b7a10a1646f677f8474c6c81fd606705536224","6f8cddc7df7a436fac9367ac571915868474d170",1);
        new Catalog(73000,"hu_HU-anna-medium",63201424,"33ec97c272e650e528fb164939bc782517f50c0f0fd3c3ef9235d5b98300c67c","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",1);
        new Catalog(74000,"hu_HU-berta-medium",63201424,"c618da4ac9b5bec3a859e0a46d84733d7feef15571d4b47a94879f62b4e8dd9b","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(75000,"hu_HU-imre-medium",63201424,"4f242eb3c6cc5c5183fa457a734d434ed359b65b707827884a416fb071ffc06c","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",1);
        new Catalog(76000,"id_ID-news_tts-medium",62946438,"3c2e55d7b8485b9c132383f07e6fc6807b54ed8d6f4a8f54d1d4d4740d2b54ff","6f8cddc7df7a436fac9367ac571915868474d170",1);
        new Catalog(77000,"is_IS-bui-medium",76495595,"f3bb6b8956952f04155ee80efab349ff89da9be7112d320bedd7e429f6099f1b","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(78000,"is_IS-salka-medium",76495595,"215ed100f058f876eaf6ce1f83845bd14fa3497fd4a261d10079c69f2a59798e","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(79000,"is_IS-steinn-medium",76495595,"de85e6f3e75f5de0a1e66e5e595e28811961ccf05b1245a596cb6d98100a085e","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(80000,"is_IS-ugla-medium",76495595,"289559fecb632c2febfb64c1c367bc1791bc0372ecdcf008e13078443d3c5fdc","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(81000,"it_IT-paola-medium",63511166,"cbe315465f8a0be7db8b40f922fe906cf202996b0e15d388c540e9ac3d4b7fd7","fb92f00ea171e39d497017930a63f17dfb7e7ab6",1);
        new Catalog(82000,"it_IT-riccardo-x_low",28130919,"9257d8a673115e996f29b6183a8f672008f2b8c537894a675addf347aa7e45b6","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(83000,"ka_GE-natia-medium",63201423,"d30263fca3304a79a9cf81bb7454e7670652226ce9d55b2c6e4adb985083212a","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
        new Catalog(84000,"kk_KZ-iseke-x_low",28130918,"35af0c47fec0360a90bd8f21c991a60604d6a2164d191f7fd2ad9256f9eba974","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(85000,"kk_KZ-issai-high",127864385,"2a2e21c96f21dae5e160c55f0ab969e9fb71f355b33d81ffd2d6c3927b1c9aef","112a2083f80b8eee7af6ca02e18f036d03ab1495",6);
        new Catalog(86000,"kk_KZ-raya-x_low",28130918,"baad444337eabcf0b5af65a260135748dd020a01ca0fa2fdf50d5f9eaf6893a3","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(87000,"lb_LU-marylux-medium",63201428,"490b2917381905f638b16b83eb208bf4c49bcc09abc94b6d019cdcf90f125401","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(88000,"lv_LV-aivars-medium",63511166,"a85a008f63feb962cd6631415ad2aa98bb1861cdf5971fc13b8f45d5a3ff366d","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(89000,"ne_NP-chitwan-medium",62950216,"4c0220bc13a665add2bef76bd6d40fedcc2273731c933c4cdf3bf3c1440ae1e9","6f8cddc7df7a436fac9367ac571915868474d170",1);
        new Catalog(90000,"ne_NP-google-medium",76766529,"3793a5acad5a4909b01ab845ff73ee49df4051e5e8742cbc7cbbfc6b6a7e61a4","82449830b618abdb4d2f1a2de38db6c322d906d4",18);
        new Catalog(91000,"nl_BE-nathalie-medium",63201420,"d6901ce5548dc4ca2d7f42fd5e53647fdd790b5b6a4350aa8b4e24adc3e903dc","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(92000,"nl_BE-rdh-medium",63104652,"45260062e54e44270d6e3b57c082b3d0d7085e4b542fa2909cf212ffad4b73a0","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(93000,"nl_NL-mls-medium",76584373,"9e3d6e14dd200cc1f077d8d92d9bc5ec9a489bb55c8feedaca41c5529f335f94","c4aa7526c5ad10fc5dcb6a85f665e183d49375d3",52);
        new Catalog(94000,"nl_NL-mls_5809-low",63104652,"f6af8d7f517f55593edbd925bb4b3933462df1e1f3a17a70e28d0d2cca310203","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(95000,"nl_NL-mls_7432-low",63104652,"995265c7bc98a418cf4cf3efab0fcf4ed3a80972172034d6758da3a907a94776","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(96000,"no_NO-talesyntese-medium",63201424,"8027a2c33f6dc30e137a0f7f15022c07ef2d0e56300a5dfc29e38408970a0ddf","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(97000,"pl_PL-darkman-medium",63201421,"fe8df9888ce02d985472355b3cad5fa2267c8bffa7c09438029bb16d07060adc","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
        new Catalog(98000,"pl_PL-gosia-medium",63201421,"6e02e04a26ff2a96fe5780dad58df0d5249177ba96a6bbe1fe2ba5a6714d17e4","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
        new Catalog(99000,"pl_PL-mc_speech-medium",63201421,"64beff4c49496734822f4429c4fd8be90e752a08196de6fc4cda6af8ce851cbd","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(100000,"pl_PL-mls_6892-low",63104653,"251fe5f77e7a5dcb0559667049ae5eae0fbad1070ad4cd930caf59d53657b91e","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(101000,"pt_BR-cadu-medium",62950207,"b6318f52e2c7ed8a9ac90caec529180aad581958b31e90f99cf3690a830a8ed7","6f8cddc7df7a436fac9367ac571915868474d170",1);
        new Catalog(102000,"pt_BR-edresson-low",63104660,"912728fca27834ee8184eb9e597b85338105f14bf798906d94d8390d0e81bb62","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(103000,"pt_BR-faber-medium",63201428,"39fb6b580d6d40a3230b7a9d0851d282074537b9694892b5b3cd90ff87c6cbb3","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
        new Catalog(104000,"pt_BR-jeff-medium",62950207,"e5a8c799ee3782114eb788999a97f58fac5994f5444777d807d8930cb4c1cad7","6f8cddc7df7a436fac9367ac571915868474d170",1);
        new Catalog(105000,"ru_RU-denis-medium",63201422,"f0129d8cbd0fef7df16a101d0cd302b25a8fd8bbda7b11af885b1e9f3e974dcf","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
        new Catalog(106000,"ru_RU-dmitri-medium",63201422,"9d6319458fe67d443586aa2c2fe99b6f0d8b92ac9496168204442ef93d6b64e6","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
        new Catalog(107000,"ru_RU-irina-medium",63201422,"c88536aaa9d823b20d1225e19759553bff546bc09cbf186d9d40919665be03bc","544d02ab1abd9aca5bafb16a7ea295c2688731dd",1);
        new Catalog(108000,"ru_RU-ruslan-medium",63201422,"43d3e034b04abe67c9ceab09a062617260e71804f55779cc68979a7b3e434064","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(109000,"sk_SK-lili-medium",63201421,"4184b6990b4cd832ed7889abbeaff217d96cb1eb168c29231168b0d8c4848993","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(110000,"sl_SI-artur-medium",63200622,"7e0c703d8cd2577e669e1dcb95d1cf47b06a8abfdd08c50890508d69f6528c70","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(111000,"sr_RS-serbski_institut-medium",76733743,"d692a8f22c68a5294fbd744392f1e213efd171989b935ef7ad72329b2500d2ff","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",2);
        new Catalog(112000,"sv_SE-lisa-medium",63511195,"39bbb14313b3fa45dbf98f992bd6e53cad22b445ee19d1b4f84889adf44fb548","60a34a759e383bc7f72c2f0848b5c13afb4f80c9",1);
        new Catalog(113000,"sv_SE-nst-medium",63104654,"61dd6f6a45801fb51117a74cff17957428d7156d747b163fa1fbb9c1df26278d","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(114000,"sw_CD-lanfrica-medium",63201438,"1476cf51ff6cee33b34b966781abce544cd85b038cfb88171b7cad96f7eecd8b","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(115000,"tr_TR-dfki-medium",63201422,"35c924643ba76043184b4b685b468ef8e06492d1c6eb029fbe12cac63b56ff82","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(116000,"uk_UA-lada-x_low",20628943,"23412cc9d3d025a06080b25c1cc3362bf7c216d3466e40c6fbf6547cde3a9943","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(117000,"vi_VN-25hours_single-low",63104657,"1176cdcf4317eab6ab59e5044bb45ac408e0d9704a8978b017a6b1f58a338241","112a2083f80b8eee7af6ca02e18f036d03ab1495",1);
        new Catalog(118000,"vi_VN-vais1000-medium",63201425,"7264e130a2f2e62c2dd586e3790ba054b669f9f72a2bdb2c0d60207136611576","82449830b618abdb4d2f1a2de38db6c322d906d4",1);
        new Catalog(119000,"vi_VN-vivos-x_low",27789545,"9344614b4d7462d100cd78ad808172899e22c8d2dd611b5116ead470a2f312ab","112a2083f80b8eee7af6ca02e18f036d03ab1495",65);
        new Catalog(120000,"zh_CN-huayan-medium",63201423,"04234ec24907e9efa7e153669e07d4e0cf6d260adc005323aa929386dae53f86","faf0ab137b386bdfbe74f0b4f1a4c9d839d893f4",1);
    }
}
