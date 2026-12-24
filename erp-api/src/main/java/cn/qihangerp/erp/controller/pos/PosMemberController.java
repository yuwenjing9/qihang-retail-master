package cn.qihangerp.erp.controller.pos;

import cn.qihangerp.common.AjaxResult;
import cn.qihangerp.common.PageQuery;
import cn.qihangerp.common.PageResult;
import cn.qihangerp.common.TableDataInfo;
import cn.qihangerp.model.entity.OmsShopMember;
import cn.qihangerp.security.common.BaseController;
import cn.qihangerp.security.common.SecurityUtils;
import cn.qihangerp.service.OmsShopMemberService;
import lombok.AllArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * 会员查询Controller（POS收银用）
 * 复用 oms_shop_member 表
 */
@AllArgsConstructor
@RestController
@RequestMapping("/pos-api/member")
public class PosMemberController extends BaseController {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    private final OmsShopMemberService memberService;

    /**
     * 按手机号查询会员（收银台输入手机号）
     */
    @GetMapping("/phone/{phone}")
    public AjaxResult getByPhone(@PathVariable String phone) {
        OmsShopMember member = memberService.queryByPhone(phone, null);
        if (member == null) {
            return AjaxResult.error("未找到该手机号对应的会员");
        }
        return success(member);
    }

    /**
     * 按会员ID查询
     */
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        OmsShopMember member = memberService.getById(id);
        if (member == null) {
            return AjaxResult.error("会员不存在");
        }
        return success(member);
    }

    /**
     * 新增会员（收银时快速注册）
     */
    @PostMapping
    public AjaxResult add(@RequestBody OmsShopMember member) {
        String phone = member.getPhone() == null ? "" : member.getPhone().trim();
        if (!PHONE_PATTERN.matcher(phone).matches()) {
            return AjaxResult.error("手机号格式不正确，请输入 11 位中国大陆手机号");
        }
        if (!StringUtils.hasText(member.getName())) {
            return AjaxResult.error("会员姓名不能为空");
        }
        member.setPhone(phone);
        // 检查手机号是否已存在
        if (memberService.existsByPhone(phone, member.getMerchantId())) {
            return AjaxResult.error("该手机号已注册");
        }
        LocalDateTime now = LocalDateTime.now();
        member.setCreateOn(now);
        member.setUpdateOn(now);
        if (member.getStatus() == null) member.setStatus(0);
        return toAjax(memberService.save(member));
    }

    /**
     * 修改会员信息
     */
    @PutMapping
    public AjaxResult edit(@RequestBody OmsShopMember member) {
        if (member.getId() == null) return AjaxResult.error("会员ID不能为空");
        OmsShopMember existing = memberService.getById(member.getId());
        if (existing == null) return AjaxResult.error("会员不存在");

        if (StringUtils.hasText(member.getPhone())) {
            String phone = member.getPhone().trim();
            if (!PHONE_PATTERN.matcher(phone).matches()) {
                return AjaxResult.error("手机号格式不正确，请输入 11 位中国大陆手机号");
            }
            if (!phone.equals(existing.getPhone())
                    && memberService.existsByPhone(phone, existing.getMerchantId())) {
                return AjaxResult.error("该手机号已注册");
            }
            member.setPhone(phone);
        }
        OmsShopMember update = new OmsShopMember();
        update.setId(member.getId());
        update.setPhone(member.getPhone() != null ? member.getPhone() : existing.getPhone());
        update.setName(member.getName() != null ? member.getName() : existing.getName());
        update.setProvince(member.getProvince());
        update.setCity(member.getCity());
        update.setCounty(member.getCounty());
        update.setTown(member.getTown());
        update.setAddress(member.getAddress());
        update.setStatus(member.getStatus() != null ? member.getStatus() : existing.getStatus());
        update.setRemark(member.getRemark());
        update.setGender(member.getGender());
        update.setBirthday(member.getBirthday());
        update.setLevelId(member.getLevelId());
        update.setLevelName(member.getLevelName());
        update.setTotalConsumption(member.getTotalConsumption());
        update.setVisitCount(member.getVisitCount());
        update.setPoints(member.getPoints());
        update.setStoredBalance(member.getStoredBalance());
        update.setLastVisitTime(member.getLastVisitTime());
        update.setUpdateOn(LocalDateTime.now());
        return toAjax(memberService.updateById(update));
    }

    /**
     * 删除会员（仅超级管理员）
     */
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        if (!SecurityUtils.isAdmin(getLoginUser().getUserId()) && !"admin".equals(getUsername())) {
            return AjaxResult.error("仅超级管理员可删除会员");
        }
        if (ids == null || ids.length == 0) return AjaxResult.error("请选择要删除的会员");
        return toAjax(memberService.removeByIds(Arrays.asList(ids)));
    }

    /**
     * 查询会员列表
     */
    @GetMapping("/list")
    public TableDataInfo list(OmsShopMember query, PageQuery pageQuery) {
        PageResult<OmsShopMember> pageList = memberService.queryPageList(query, pageQuery);
        return getDataTable(pageList);
    }
}
